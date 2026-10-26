package app.kurumi.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.drive.DriveFailure
import kotlinx.coroutines.runBlocking

/**
 * Media3 DataSource that streams a Drive file (`files/{id}?alt=media`).
 *
 * - Injects a fresh `Authorization: Bearer` header on every open (ExoPlayer re-opens
 *   with a new Range for each seek, so seeking is native HTTP Range).
 * - Refreshes the token and retries once on 401, backs off on rate limits,
 *   fails fast on "download quota exceeded" - all via the shared [DriveCallExecutor].
 * - Rethrows the original [HttpDataSource.InvalidResponseCodeException] so ExoPlayer's
 *   own error handling keeps working.
 */
@OptIn(UnstableApi::class)
class DriveDataSource(
    private val upstream: HttpDataSource,
    private val executor: DriveCallExecutor,
) : DataSource {

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long = runBlocking {
        executor.execute { token ->
            upstream.close()
            upstream.open(dataSpec.withAdditionalHeaders(mapOf("Authorization" to "Bearer $token")))
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = upstream.read(buffer, offset, length)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    companion object {
        /** Maps Media3's HTTP exception to our Drive failure classes. */
        fun classify(t: Throwable): DriveFailure? {
            val e = t as? HttpDataSource.InvalidResponseCodeException ?: return null
            return DriveErrors.classify(e.responseCode, DriveErrors.parseReason(e.responseBody.decodeToString()))
        }

        /** Human readable message for a playback failure cause chain. */
        fun userMessage(t: Throwable?): String {
            var c = t
            while (c != null) {
                val http = c as? HttpDataSource.InvalidResponseCodeException
                if (http != null) {
                    val reason = DriveErrors.parseReason(http.responseBody.decodeToString())
                    return DriveErrors.userMessage(
                        app.kurumi.core.drive.DriveHttpException(http.responseCode, reason, http.responseMessage ?: ""),
                    )
                }
                if (c is app.kurumi.core.auth.AuthRequiredException) return "Please sign in to Google again."
                c = c.cause
            }
            return t?.message ?: "Playback failed."
        }
    }
}

@OptIn(UnstableApi::class)
class DriveDataSourceFactory(private val executor: DriveCallExecutor) : DataSource.Factory {
    private val http = DefaultHttpDataSource.Factory()
        .setUserAgent("Kurumi/1.0 (Android)")
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)
        .setAllowCrossProtocolRedirects(true)

    override fun createDataSource(): DataSource = DriveDataSource(http.createDataSource(), executor)
}
