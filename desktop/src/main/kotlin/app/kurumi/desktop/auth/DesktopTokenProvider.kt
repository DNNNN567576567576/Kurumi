package app.kurumi.desktop.auth

import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.auth.TokenProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun needsRefresh(expiresAtMs: Long, nowMs: Long): Boolean = nowMs >= expiresAtMs - 60_000

/** Desktop auth facade: sign in/out, current account, and the [TokenProvider] for Drive. */
class DesktopTokenProvider(
    private val oauth: DesktopOAuth = DesktopOAuth(),
    private val store: AuthStore = AuthStore(),
    private val now: () -> Long = System::currentTimeMillis,
    private val envToken: () -> String? = { System.getenv("KURUMI_DRIVE_TOKEN") }, // dev override
) : TokenProvider {
    private val _account = MutableStateFlow(store.load()?.let { Account(it.email) })
    val currentAccount: StateFlow<Account?> = _account.asStateFlow()
    val tokenProvider: TokenProvider get() = this
    val isConfigured get() = oauth.isConfigured

    private val lock = Mutex() // single in-flight refresh
    private var cached: String? = null
    private var cachedExpiry = 0L

    suspend fun signIn(): Result<Account> = try {
        val r = oauth.authorize()
        val refresh = r.refreshToken ?: throw OAuthException("Google did not return a refresh token; try again.")
        val acct = Account(r.email ?: "Google account")
        lock.withLock {
            store.save(StoredAuth(refresh, acct.email, r.expiresAtMs))
            cached = r.accessToken
            cachedExpiry = r.expiresAtMs
        }
        _account.value = acct
        Result.success(acct)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun signOut() {
        cached = null
        cachedExpiry = 0
        store.clear()
        _account.value = null
    }

    override suspend fun accessToken(forceRefresh: Boolean): String {
        envToken()?.takeIf { it.isNotBlank() }?.let { return it }
        return lock.withLock {
            val tok = cached
            if (!forceRefresh && tok != null && !needsRefresh(cachedExpiry, now())) return@withLock tok
            val saved = store.load() ?: throw AuthRequiredException()
            try {
                val r = oauth.refresh(saved.refreshToken)
                cached = r.accessToken
                cachedExpiry = r.expiresAtMs
                r.refreshToken?.let { store.save(saved.copy(refreshToken = it, accessExpiresAtMs = r.expiresAtMs)) }
                r.accessToken
            } catch (_: InvalidGrantException) {
                signOut()
                throw AuthRequiredException()
            }
        }
    }
}
