package app.kurumi.core.drive

import app.kurumi.core.auth.TokenProvider
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Backoff settings; defaults follow Google's recommended truncated exponential backoff. */
data class RetryPolicy(
    val maxTransientRetries: Int = 5,
    val initialDelayMs: Long = 1_000,
    val maxDelayMs: Long = 32_000,
    val jitterMs: Long = 1_000,
) {
    fun delayFor(attempt: Int, random: Random = Random.Default): Long {
        val base = (initialDelayMs shl attempt.coerceAtMost(20)).coerceAtMost(maxDelayMs)
        return base + if (jitterMs > 0) random.nextLong(jitterMs) else 0
    }
}

/**
 * Runs a Drive call with:
 *  - a fresh token injected,
 *  - exactly one token refresh + retry on 401,
 *  - exponential backoff on rate limits / 5xx,
 *  - immediate failure on download-quota / not-found / other errors.
 *
 * Shared by the REST client and the video data source so behaviour is identical.
 */
class DriveCallExecutor(
    private val tokens: TokenProvider,
    private val policy: RetryPolicy = RetryPolicy(),
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val classify: (Throwable) -> DriveFailure? = DriveErrors::classify,
) {
    suspend fun <T> execute(block: suspend (token: String) -> T): T {
        var refreshed = false
        var transientAttempts = 0
        var token = tokens.accessToken(forceRefresh = false)
        while (true) {
            try {
                return block(token)
            } catch (t: Throwable) {
                when (classify(t)) {
                    DriveFailure.Unauthorized -> {
                        if (refreshed) throw t
                        refreshed = true
                        token = tokens.accessToken(forceRefresh = true)
                    }
                    DriveFailure.Transient -> {
                        if (transientAttempts >= policy.maxTransientRetries) throw t
                        sleep(policy.delayFor(transientAttempts))
                        transientAttempts++
                    }
                    else -> throw t
                }
            }
        }
    }
}
