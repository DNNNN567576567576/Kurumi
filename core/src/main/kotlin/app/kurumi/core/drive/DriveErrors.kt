package app.kurumi.core.drive

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** HTTP failure coming back from the Drive API (or a stream request). */
class DriveHttpException(
    val code: Int,
    val reason: String?,
    message: String,
) : Exception("Drive HTTP $code${reason?.let { " ($it)" } ?: ""}: $message")

/** What kind of failure happened, which decides how we react. */
sealed interface DriveFailure {
    /** Token expired/revoked: refresh token and retry once. */
    data object Unauthorized : DriveFailure

    /** Per-user or per-project rate limit, or 5xx: retry with exponential backoff. */
    data object Transient : DriveFailure

    /** Drive's per-file download quota is exhausted; retrying now will not help. */
    data object DownloadQuotaExceeded : DriveFailure

    data object NotFound : DriveFailure

    data object Fatal : DriveFailure
}

object DriveErrors {
    private val RATE_LIMIT_REASONS = setOf("rateLimitExceeded", "userRateLimitExceeded", "backendError")
    private val QUOTA_REASONS = setOf("downloadQuotaExceeded", "quotaExceeded", "dailyLimitExceeded")

    private val json = Json { ignoreUnknownKeys = true }

    /** Extracts `error.errors[0].reason` from a Drive JSON error body, if present. */
    fun parseReason(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return runCatching {
            val error = json.parseToJsonElement(body).jsonObject["error"]?.jsonObject ?: return null
            error["errors"]?.jsonArray?.firstOrNull()?.jsonObject?.get("reason")?.jsonPrimitive?.content
                ?: error["status"]?.jsonPrimitive?.content
        }.getOrNull()
    }

    fun classify(code: Int, reason: String?): DriveFailure = when {
        code == 401 -> DriveFailure.Unauthorized
        code == 404 -> DriveFailure.NotFound
        code == 429 -> DriveFailure.Transient
        code == 403 && reason in QUOTA_REASONS -> DriveFailure.DownloadQuotaExceeded
        code == 403 && reason in RATE_LIMIT_REASONS -> DriveFailure.Transient
        code in 500..599 -> DriveFailure.Transient
        else -> DriveFailure.Fatal
    }

    fun classify(t: Throwable): DriveFailure? =
        (t as? DriveHttpException)?.let { classify(it.code, it.reason) }

    /** Human-readable message for error UI. */
    fun userMessage(t: Throwable): String = when (classify(t)) {
        DriveFailure.DownloadQuotaExceeded ->
            "Google Drive's download quota for this file is used up. It usually resets within 24 hours."
        DriveFailure.Transient -> "Google Drive is rate-limiting requests. Please try again in a moment."
        DriveFailure.Unauthorized -> "Your Google session expired. Please sign in again."
        DriveFailure.NotFound -> "This file no longer exists on Google Drive."
        DriveFailure.Fatal, null -> t.message ?: "Something went wrong."
    }
}
