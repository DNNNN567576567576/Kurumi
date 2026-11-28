package app.kurumi.desktop.player

import app.kurumi.core.auth.TokenProvider
import app.kurumi.core.drive.DriveApi
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.Executors

/**
 * Local loopback HTTP Range proxy (`http://127.0.0.1:{port}/stream/{fileId}`) that
 * injects the Google Drive `Authorization: Bearer <token>` header so desktop players
 * like libVLC (`vlcj`) or external players can stream and seek smoothly via HTTP Range.
 */
class LocalDriveStreamProxy(
    private val tokenProvider: TokenProvider,
) : AutoCloseable {

    private val server: HttpServer = HttpServer.create(
        InetSocketAddress(InetAddress.getLoopbackAddress(), 0),
        0,
    ).apply {
        executor = Executors.newCachedThreadPool()
        createContext("/stream") { exchange ->
            handleStreamRequest(exchange)
        }
        start()
    }

    val port: Int
        get() = server.address.port

    fun streamUrl(driveFileId: String): String =
        "http://127.0.0.1:$port/stream/$driveFileId"

    private fun handleStreamRequest(exchange: HttpExchange) {
        try {
            val fileId = exchange.requestURI.path.removePrefix("/stream/").substringBefore('/').trim() // optional trailing /name.ext helps VLC pick the subtitle format
            if (fileId.isEmpty()) {
                exchange.sendResponseHeaders(400, -1)
                exchange.close()
                return
            }

            val token = runBlocking { tokenProvider.accessToken(forceRefresh = false) }
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            val upstreamConn = openUpstream(fileId, token, rangeHeader)
            val statusCode = if (upstreamConn.responseCode == 401) {
                upstreamConn.disconnect()
                val refreshed = runBlocking { tokenProvider.accessToken(forceRefresh = true) }
                openUpstream(fileId, refreshed, rangeHeader).also {
                    forwardResponse(exchange, it)
                }.responseCode
            } else {
                forwardResponse(exchange, upstreamConn)
                upstreamConn.responseCode
            }
            if (statusCode < 0) exchange.close()
        } catch (_: Throwable) {
            runCatching { exchange.close() }
        }
    }

    private fun openUpstream(fileId: String, token: String, rangeHeader: String?): HttpURLConnection {
        val url = URL(DriveApi.mediaUrl(fileId))
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            if (!rangeHeader.isNullOrBlank()) {
                setRequestProperty("Range", rangeHeader)
            }
        }
    }

    private fun forwardResponse(exchange: HttpExchange, upstream: HttpURLConnection) {
        try {
            val status = upstream.responseCode
            for (headerName in listOf("Content-Type", "Content-Range", "Accept-Ranges")) {
                upstream.getHeaderField(headerName)?.let { value ->
                    exchange.responseHeaders.set(headerName, value)
                }
            }
            val contentLength = upstream.contentLengthLong
            exchange.sendResponseHeaders(status, if (contentLength > 0) contentLength else 0L)

            val input = if (status in 200..299) upstream.inputStream else upstream.errorStream
            input?.use { inp ->
                exchange.responseBody.use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = inp.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                    }
                }
            }
        } finally {
            upstream.disconnect()
        }
    }

    override fun close() {
        server.stop(0)
    }
}
