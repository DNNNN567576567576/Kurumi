package app.kurumi.auth

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.auth.TokenProvider
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthState {
    data object Checking : AuthState
    data object SignedIn : AuthState
    /** User must pick an account / grant Drive access. [consent] is null if we must call [GoogleDriveAuth.authorize] first. */
    data class NeedsSignIn(val consent: PendingIntent?, val error: String? = null) : AuthState
}

/**
 * Google Drive authorization via Google Play services' AuthorizationClient (scope drive.readonly).
 *
 * Play services owns the grant and refreshes tokens itself, so after the first consent
 * every later [authorize] call returns a fresh token silently - no re-login per launch.
 * Android OAuth clients are matched by package name + SHA-1, so no client ID is needed in code.
 */
class GoogleDriveAuth(private val context: Context) : TokenProvider {

    private val client = Identity.getAuthorizationClient(context)
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_READONLY)))
        .build()

    private val mutex = Mutex()
    @Volatile private var cachedToken: String? = null
    @Volatile private var cachedAt: Long = 0

    private val _state = MutableStateFlow<AuthState>(AuthState.Checking)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    /** Tries to get a token silently; moves state to SignedIn or NeedsSignIn. */
    suspend fun authorize() {
        runCatching { accessToken(forceRefresh = false) }
            .onFailure { e ->
                if (_state.value !is AuthState.NeedsSignIn) {
                    _state.value = AuthState.NeedsSignIn(null, e.message)
                }
            }
    }

    /** Call with the Intent returned from the consent screen. */
    suspend fun onConsentResult(data: Intent?) {
        try {
            val result = client.getAuthorizationResultFromIntent(data)
            accept(result)
        } catch (e: Exception) {
            _state.value = AuthState.NeedsSignIn(null, "Sign-in cancelled or failed: ${e.message}")
        }
    }

    override suspend fun accessToken(forceRefresh: Boolean): String = mutex.withLock {
        val cached = cachedToken
        if (forceRefresh && cached != null) {
            withContext(Dispatchers.IO) { runCatching { GoogleAuthUtil.clearToken(context, cached) } }
            cachedToken = null
        } else if (cached != null && System.currentTimeMillis() - cachedAt < TOKEN_REUSE_MS) {
            return cached
        }
        val result = client.authorize(request).await()
        if (result.hasResolution()) {
            _state.value = AuthState.NeedsSignIn(result.pendingIntent)
            throw AuthRequiredException()
        }
        accept(result)
    }

    private fun accept(result: AuthorizationResult): String {
        val token = result.accessToken ?: run {
            _state.value = AuthState.NeedsSignIn(null, "Google returned no access token")
            throw AuthRequiredException("No access token")
        }
        cachedToken = token
        cachedAt = System.currentTimeMillis()
        _state.value = AuthState.SignedIn
        return token
    }

    /** Clears the local token cache and forces account/consent resolution when requested. */
    suspend fun signOut() {
        mutex.withLock {
            val token = cachedToken
            if (token != null) {
                withContext(Dispatchers.IO) { runCatching { GoogleAuthUtil.clearToken(context, token) } }
            }
            cachedToken = null
            cachedAt = 0
            _state.value = AuthState.NeedsSignIn(null)
        }
    }

    companion object {
        const val DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"
        /** Access tokens live 60 min; re-ask Play services (cheap, local) after 45. */
        private const val TOKEN_REUSE_MS = 45 * 60 * 1000L
    }
}
