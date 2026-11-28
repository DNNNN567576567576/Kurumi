package app.kurumi.core.sync

import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.drive.DriveHttpException
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The token lacks the drive.appdata scope (or the user is not signed in); the user must grant it. */
class SyncNeedsPermission(message: String = "Drive app-data permission needed") : Exception(message)

/** Where the merged [SyncDocument] lives remotely. */
interface SyncRemote {
    /** The stored document, or null when none exists yet. */
    suspend fun read(): SyncDocument?
    suspend fun write(doc: SyncDocument)
}

/**
 * A single `kurumi-sync.json` in the user's hidden Drive appDataFolder (needs scope drive.appdata).
 * If two devices ever create it concurrently, every device settles on the oldest file.
 */
class DriveAppDataStore(
    engineClient: HttpClient,
    private val executor: DriveCallExecutor,
) : SyncRemote {
    private val client = engineClient.config { expectSuccess = false }
    @Volatile private var fileId: String? = null

    override suspend fun read(): SyncDocument? {
        val id = findFileId() ?: return null
        val text = try {
            call { token -> client.get("${DriveApi.BASE}/files/$id") { auth(token); parameter("alt", "media") } }
        } catch (e: DriveHttpException) {
            if (e.code != 404) throw e
            fileId = null // deleted behind our back: treat as empty, the next write recreates it
            return null
        }
        return if (text.isBlank()) null else SyncDocument.decode(text)
    }

    override suspend fun write(doc: SyncDocument) {
        val body = doc.encode()
        val id = fileId ?: findFileId()
        if (id != null) {
            try {
                call { token ->
                    client.patch("$UPLOAD/files/$id") {
                        auth(token)
                        parameter("uploadType", "media")
                        setBody(TextContent(body, ContentType.Application.Json))
                    }
                }
                return
            } catch (e: DriveHttpException) {
                if (e.code != 404) throw e
                fileId = null
            }
        }
        val boundary = "kurumi-sync-boundary"
        val multipart = buildString {
            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            append("""{"name":"$FILE_NAME","parents":["appDataFolder"]}""")
            append("\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n")
            append(body)
            append("\r\n--$boundary--\r\n")
        }
        val created = call { token ->
            client.post("$UPLOAD/files") {
                auth(token)
                parameter("uploadType", "multipart")
                parameter("fields", "id")
                setBody(TextContent(multipart, ContentType.parse("multipart/related; boundary=$boundary")))
            }
        }
        fileId = json.parseToJsonElement(created).jsonObject["id"]?.jsonPrimitive?.content
    }

    private suspend fun findFileId(): String? {
        fileId?.let { return it }
        val text = call { token ->
            client.get("${DriveApi.BASE}/files") {
                auth(token)
                parameter("spaces", "appDataFolder")
                parameter("q", "name = '$FILE_NAME' and trashed = false")
                parameter("orderBy", "createdTime")
                parameter("fields", "files(id)")
                parameter("pageSize", "10")
            }
        }
        return json.parseToJsonElement(text).jsonObject["files"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
            .also { fileId = it }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.auth(token: String) =
        header(HttpHeaders.Authorization, "Bearer $token")

    /** Runs through the shared executor (token refresh + backoff); a scope error becomes [SyncNeedsPermission]. */
    private suspend fun call(request: suspend (String) -> HttpResponse): String = try {
        executor.execute { token ->
            val response = request(token)
            val text = response.bodyAsText()
            if (!response.status.isSuccess()) {
                throw DriveHttpException(response.status.value, DriveErrors.parseReason(text), response.status.description)
            }
            text
        }
    } catch (e: DriveHttpException) {
        if (e.code == 403 && e.reason in SCOPE_REASONS) throw SyncNeedsPermission()
        throw e
    }

    companion object {
        const val FILE_NAME = "kurumi-sync.json"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        private val SCOPE_REASONS = setOf("insufficientPermissions", "PERMISSION_DENIED", "ACCESS_TOKEN_SCOPE_INSUFFICIENT")
        private val json = Json { ignoreUnknownKeys = true }
    }
}
