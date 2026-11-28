package app.kurumi.desktop.auth

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthTest {
    @Test
    fun pkceRfc7636Vector() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun stateMismatchRejected() {
        assertFailsWith<OAuthException> { codeFromCallback(mapOf("code" to "c", "state" to "bad"), "good") }
        assertFailsWith<OAuthException> { codeFromCallback(mapOf("error" to "access_denied", "state" to "good"), "good") }
        assertEquals("c", codeFromCallback(mapOf("code" to "c", "state" to "good"), "good"))
    }

    @Test
    fun refreshDecision() {
        assertFalse(needsRefresh(expiresAtMs = 200_000, nowMs = 100_000))
        assertTrue(needsRefresh(expiresAtMs = 150_000, nowMs = 100_000)) // within 60s
        assertTrue(needsRefresh(expiresAtMs = 90_000, nowMs = 100_000))
    }

    @Test
    fun authFileRoundTrip() {
        val f = File.createTempFile("auth", ".json").also { it.deleteOnExit() }
        val store = AuthStore(f, object : SecretProtector {
            override fun protect(plain: String) = "x:" + plain.reversed()
            override fun unprotect(stored: String) = stored.removePrefix("x:").reversed()
        })
        store.save(StoredAuth("refresh-123", "a@b.c", 42))
        assertFalse(f.readText().contains("refresh-123"))
        assertEquals(StoredAuth("refresh-123", "a@b.c", 42), store.load())
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun emailFromIdTokenPayload() {
        val p = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("""{"email":"me@x.com"}""".toByteArray())
        assertEquals("me@x.com", emailFromIdToken("h.$p.s"))
    }
}
