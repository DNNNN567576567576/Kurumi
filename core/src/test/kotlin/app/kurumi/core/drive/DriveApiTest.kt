package app.kurumi.core.drive

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DriveApiTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun api(engine: MockEngine) = DriveApi(
        HttpClient(engine),
        DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}),
    )

    @Test
    fun `listChildren follows every page and resolves shortcuts`() = runTest {
        val pageTokens = mutableListOf<String?>()
        val engine = MockEngine { request ->
            val pageToken = request.url.parameters["pageToken"]
            pageTokens += pageToken
            assertTrue(request.headers[HttpHeaders.Authorization]!!.startsWith("Bearer token-"))
            assertEquals("true", request.url.parameters["supportsAllDrives"])
            assertEquals("'folder1' in parents and trashed = false", request.url.parameters["q"])
            val body = when (pageToken) {
                null -> """{"nextPageToken":"p2","files":[
                    {"id":"a","name":"Movie.2019.1080p.mkv","mimeType":"video/x-matroska","size":"123"}]}"""
                "p2" -> """{"nextPageToken":"p3","files":[
                    {"id":"f","name":"Anime","mimeType":"application/vnd.google-apps.folder"}]}"""
                else -> """{"files":[
                    {"id":"s","name":"Shared Show","mimeType":"application/vnd.google-apps.shortcut",
                     "shortcutDetails":{"targetId":"target","targetMimeType":"application/vnd.google-apps.folder"}}]}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders)
        }

        val items = api(engine).listChildren("folder1")

        assertEquals(listOf(null, "p2", "p3"), pageTokens)
        assertEquals(3, items.size)
        // folders first
        assertTrue(items[0].isFolder && items[1].isFolder)
        val shortcut = items.first { it.name == "Shared Show" }
        assertEquals("target", shortcut.id)
        assertEquals("s", shortcut.viaShortcutId)
        val movie = items.first { it.id == "a" }
        assertEquals(123L, movie.size)
        assertTrue(movie.isVideo)
    }

    @Test
    fun `rate limited page is retried`() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            if (calls == 1) {
                respond(
                    """{"error":{"code":403,"errors":[{"reason":"rateLimitExceeded"}]}}""",
                    HttpStatusCode.Forbidden, jsonHeaders,
                )
            } else {
                respond("""{"files":[]}""", HttpStatusCode.OK, jsonHeaders)
            }
        }
        val items = api(engine).listChildren("x")
        assertEquals(0, items.size)
        assertEquals(2, calls)
    }

    @Test
    fun `findFolder escapes quotes and returns null when missing`() = runTest {
        val engine = MockEngine { request ->
            assertTrue(request.url.parameters["q"]!!.startsWith("name = 'Kurumi\\'s' and 'root' in parents"))
            respond("""{"files":[]}""", HttpStatusCode.OK, jsonHeaders)
        }
        assertNull(api(engine).findFolder("Kurumi's"))
    }

    @Test
    fun `parseReason reads drive error body`() {
        assertEquals(
            "downloadQuotaExceeded",
            DriveErrors.parseReason("""{"error":{"errors":[{"domain":"usageLimits","reason":"downloadQuotaExceeded"}],"code":403}}"""),
        )
        assertNull(DriveErrors.parseReason("not json"))
    }
}
