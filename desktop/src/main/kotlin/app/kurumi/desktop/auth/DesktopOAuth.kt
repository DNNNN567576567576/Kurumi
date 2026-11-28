package app.kurumi.desktop.auth

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class InvalidGrantException : Exception("Refresh token rejected (invalid_grant)")
class OAuthException(message: String) : Exception(message)

data class TokenResult(
    val accessToken: String,
    val expiresAtMs: Long,
    val refreshToken: String?,
    val email: String?,
)

internal object Pkce {
    private val b64 = Base64.getUrlEncoder().withoutPadding()
    private val rng = SecureRandom()

    fun randomUrlSafe(bytes: Int = 32): String = ByteArray(bytes).also(rng::nextBytes).let(b64::encodeToString)

    fun challenge(verifier: String): String =
        b64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
}

internal fun enc(s: String): String = URLEncoder.encode(s, Charsets.UTF_8)

internal fun parseQuery(q: String?): Map<String, String> =
    q.orEmpty().split('&').filter { it.contains('=') }.associate {
        val (k, v) = it.split('=', limit = 2)
        URLDecoder.decode(k, Charsets.UTF_8) to URLDecoder.decode(v, Charsets.UTF_8)
    }

/** Validates the redirect query: returns the auth code or throws. */
internal fun codeFromCallback(params: Map<String, String>, expectedState: String): String {
    params["error"]?.let { throw OAuthException("Google returned: $it") }
    if (params["state"] != expectedState) throw OAuthException("State mismatch; sign-in rejected.")
    return params["code"]?.takeIf { it.isNotBlank() } ?: throw OAuthException("No authorization code received.")
}

internal fun emailFromIdToken(idToken: String?): String? = try {
    val payload = String(Base64.getUrlDecoder().decode(idToken!!.split('.')[1]))
    Json.parseToJsonElement(payload).jsonObject["email"]?.jsonPrimitive?.contentOrNull
} catch (_: Exception) {
    null
}

internal fun callbackHtml(error: String?): String {
    val msg = if (error == null) "Signed in &mdash; you can close this tab and go back to Kurumi" else
        "Sign-in failed: " + error.replace("<", "&lt;").replace(">", "&gt;")
    return """<!doctype html><html><head><meta charset="utf-8"><title>Kurumi</title>
<style>html,body{height:100%;margin:0;background:#0B0716;color:#B69AFF;font:20px system-ui,Segoe UI,sans-serif}
body{display:flex;align-items:center;justify-content:center;text-align:center;padding:24px}</style></head>
<body><p>$msg</p></body></html>"""
}

class DesktopOAuth(
    private val clientId: String = OAuthConfig.CLIENT_ID,
    private val clientSecret: String = OAuthConfig.CLIENT_SECRET,
    private val http: HttpClient = HttpClient.newHttpClient(),
    private val openBrowser: (String) -> Unit = { java.awt.Desktop.getDesktop().browse(URI(it)) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    val isConfigured get() = clientId.isNotBlank() && clientSecret.isNotBlank()

    /** Runs the browser flow. Cancelling the calling coroutine stops the local server. */
    suspend fun authorize(timeoutMs: Long = 5 * 60_000L): TokenResult {
        if (!isConfigured) throw OAuthException(NOT_CONFIGURED)
        val verifier = Pkce.randomUrlSafe(64)
        val state = Pkce.randomUrlSafe(16)
        val result = CompletableDeferred<Map<String, String>>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/callback") { ex -> handleCallback(ex, state, result) }
        server.start()
        try {
            val redirect = "http://127.0.0.1:${server.address.port}/callback"
            val url = "https://accounts.google.com/o/oauth2/v2/auth?" + mapOf(
                "client_id" to clientId,
                "redirect_uri" to redirect,
                "response_type" to "code",
                "scope" to SCOPES,
                "state" to state,
                "code_challenge" to Pkce.challenge(verifier),
                "code_challenge_method" to "S256",
                "access_type" to "offline",
                "prompt" to "consent",
            ).entries.joinToString("&") { "${it.key}=${enc(it.value)}" }
            withContext(Dispatchers.IO) { openBrowser(url) }
            val params = withTimeout(timeoutMs) { result.await() }
            val code = codeFromCallback(params, state)
            return postToken(
                "code" to code, "code_verifier" to verifier,
                "redirect_uri" to redirect, "grant_type" to "authorization_code",
            )
        } finally {
            server.stop(0)
        }
    }

    private fun handleCallback(ex: HttpExchange, state: String, result: CompletableDeferred<Map<String, String>>) {
        val params = parseQuery(ex.requestURI.rawQuery)
        val err = runCatching { codeFromCallback(params, state) }.exceptionOrNull()?.message
        val body = callbackHtml(err).toByteArray()
        ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        ex.sendResponseHeaders(200, body.size.toLong())
        ex.responseBody.use { it.write(body) }
        result.complete(params)
    }

    /** @throws InvalidGrantException when Google rejects the refresh token. */
    suspend fun refresh(refreshToken: String): TokenResult =
        postToken("refresh_token" to refreshToken, "grant_type" to "refresh_token")

    private suspend fun postToken(vararg extra: Pair<String, String>): TokenResult = withContext(Dispatchers.IO) {
        val body = (listOf("client_id" to clientId, "client_secret" to clientSecret) + extra)
            .joinToString("&") { "${enc(it.first)}=${enc(it.second)}" }
        val req = HttpRequest.newBuilder(URI("https://oauth2.googleapis.com/token"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build()
        val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
        val obj: JsonObject = runCatching { Json.parseToJsonElement(resp.body()).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        if (resp.statusCode() !in 200..299) {
            val err = obj["error"]?.jsonPrimitive?.contentOrNull
            if (err == "invalid_grant") throw InvalidGrantException()
            throw OAuthException("Token request failed (${resp.statusCode()}${err?.let { ": $it" } ?: ""})")
        }
        val access = obj["access_token"]?.jsonPrimitive?.contentOrNull ?: throw OAuthException("No access token in response")
        val ttl = obj["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600
        TokenResult(
            accessToken = access,
            expiresAtMs = now() + ttl * 1000,
            refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull,
            email = emailFromIdToken(obj["id_token"]?.jsonPrimitive?.contentOrNull),
        )
    }

    companion object {
        const val SCOPES = "https://www.googleapis.com/auth/drive.readonly " +
            "https://www.googleapis.com/auth/drive.appdata openid email"
        const val NOT_CONFIGURED =
            "Desktop sign-in isn't set up yet: add desktopOAuthClientId/desktopOAuthClientSecret to local.properties"
    }
}
