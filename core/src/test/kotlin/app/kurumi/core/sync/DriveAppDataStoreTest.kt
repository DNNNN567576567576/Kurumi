package app.kurumi.core.sync

import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.FakeTokenProvider
import app.kurumi.core.drive.RetryPolicy
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DriveAppDataStoreTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun store(handler: (HttpRequestData) -> Pair<HttpStatusCode, String>) = DriveAppDataStore(
        HttpClient(MockEngine { req ->
            requests += req
            val (code, body) = handler(req)
            respond(body, code)
        }),
        DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}),
    )

    @Test
    fun `missing file reads as null and the first write creates it in appDataFolder`() = runTest {
        val s = store { req ->
            when (req.method) {
                HttpMethod.Get -> HttpStatusCode.OK to """{"files":[]}"""
                else -> HttpStatusCode.OK to """{"id":"new-id"}"""
            }
        }
        assertNull(s.read())
        val list = requests.single()
        assertEquals("appDataFolder", list.url.parameters["spaces"])
        assertEquals("name = 'kurumi-sync.json' and trashed = false", list.url.parameters["q"])

        s.write(SyncDocument(progress = mapOf("f" to ProgressEntry(positionMs = 1))))
        val create = requests.last()
        assertEquals(HttpMethod.Post, create.method)
        assertEquals("/upload/drive/v3/files", create.url.encodedPath)
        assertEquals("multipart", create.url.parameters["uploadType"])
        val body = (create.body as TextContent).text
        assertTrue(create.body.contentType.toString().startsWith("multipart/related"))
        assertTrue(body.contains("""{"name":"kurumi-sync.json","parents":["appDataFolder"]}"""))
        assertTrue(body.contains("\"positionMs\":1"))
        assertEquals(3, requests.size) // looks again before creating, in case another device just made it

        // later writes PATCH the created file with a media upload
        s.write(SyncDocument())
        val patch = requests.last()
        assertEquals(HttpMethod.Patch, patch.method)
        assertEquals("/upload/drive/v3/files/new-id", patch.url.encodedPath)
        assertEquals("media", patch.url.parameters["uploadType"])
    }

    @Test
    fun `existing file is read with alt=media`() = runTest {
        val s = store { req ->
            if (req.url.parameters["alt"] == "media") HttpStatusCode.OK to """{"schemaVersion":1,"progress":{"f":{"updatedAt":4}}}"""
            else HttpStatusCode.OK to """{"files":[{"id":"abc"},{"id":"dup"}]}"""
        }
        assertEquals(4L, s.read()!!.progress["f"]!!.updatedAt)
        assertEquals("/drive/v3/files/abc", requests.last().url.encodedPath)
        assertTrue(requests.last().headers["Authorization"]!!.startsWith("Bearer token-"))
    }

    @Test
    fun `missing scope surfaces SyncNeedsPermission`() = runTest {
        val s = store {
            HttpStatusCode.Forbidden to """{"error":{"code":403,"errors":[{"reason":"insufficientPermissions"}],"status":"PERMISSION_DENIED"}}"""
        }
        assertFailsWith<SyncNeedsPermission> { s.read() }
    }
}
