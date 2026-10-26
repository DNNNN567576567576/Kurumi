package app.kurumi.core.drive

import app.kurumi.core.auth.TokenProvider
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FakeTokenProvider : TokenProvider {
    var issued = 0
    val forceRefreshCalls = mutableListOf<Boolean>()
    override suspend fun accessToken(forceRefresh: Boolean): String {
        forceRefreshCalls += forceRefresh
        issued++
        return "token-$issued"
    }
}

class DriveCallExecutorTest {
    private val sleeps = mutableListOf<Long>()
    private val tokens = FakeTokenProvider()
    private val executor = DriveCallExecutor(
        tokens,
        RetryPolicy(maxTransientRetries = 3, initialDelayMs = 100, maxDelayMs = 1_000, jitterMs = 0),
        sleep = { sleeps += it },
    )

    @Test
    fun `success uses cached token without refresh`() = runTest {
        val result = executor.execute { token -> "ok:$token" }
        assertEquals("ok:token-1", result)
        assertEquals(listOf(false), tokens.forceRefreshCalls)
    }

    @Test
    fun `401 refreshes token once and retries`() = runTest {
        val seen = mutableListOf<String>()
        val result = executor.execute { token ->
            seen += token
            if (seen.size == 1) throw DriveHttpException(401, null, "Unauthorized")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf("token-1", "token-2"), seen)
        assertEquals(listOf(false, true), tokens.forceRefreshCalls)
    }

    @Test
    fun `second 401 is not retried again`() = runTest {
        var calls = 0
        assertFailsWith<DriveHttpException> {
            executor.execute<Unit> { calls++; throw DriveHttpException(401, null, "Unauthorized") }
        }
        assertEquals(2, calls)
    }

    @Test
    fun `rate limit retries with exponential backoff`() = runTest {
        var calls = 0
        val result = executor.execute { _ ->
            calls++
            if (calls <= 3) throw DriveHttpException(403, "userRateLimitExceeded", "Forbidden")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf(100L, 200L, 400L), sleeps)
    }

    @Test
    fun `gives up after max transient retries`() = runTest {
        var calls = 0
        assertFailsWith<DriveHttpException> {
            executor.execute<Unit> { calls++; throw DriveHttpException(503, null, "Unavailable") }
        }
        assertEquals(4, calls) // 1 + 3 retries
    }

    @Test
    fun `download quota exceeded fails immediately`() = runTest {
        var calls = 0
        val e = assertFailsWith<DriveHttpException> {
            executor.execute<Unit> { calls++; throw DriveHttpException(403, "downloadQuotaExceeded", "Forbidden") }
        }
        assertEquals(1, calls)
        assertEquals(DriveFailure.DownloadQuotaExceeded, DriveErrors.classify(e))
        assertEquals(emptyList(), sleeps)
    }

    @Test
    fun `unknown errors are not retried`() = runTest {
        var calls = 0
        assertFailsWith<IllegalStateException> {
            executor.execute<Unit> { calls++; error("boom") }
        }
        assertEquals(1, calls)
    }

    @Test
    fun `backoff delay is capped`() {
        val p = RetryPolicy(initialDelayMs = 1_000, maxDelayMs = 32_000, jitterMs = 0)
        assertEquals(1_000, p.delayFor(0))
        assertEquals(16_000, p.delayFor(4))
        assertEquals(32_000, p.delayFor(10))
    }
}
