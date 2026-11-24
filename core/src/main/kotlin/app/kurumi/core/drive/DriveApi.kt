package app.kurumi.core.drive

import app.kurumi.core.model.DriveItem
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json

data class DriveChangesBatch(
    val newStartPageToken: String,
    val changedFileIds: Set<String>,
    val removedFileIds: Set<String>,
    val parentsByFile: Map<String, Set<String>> = emptyMap(),
) {
    val hasChanges: Boolean get() = changedFileIds.isNotEmpty() || removedFileIds.isNotEmpty()
}

/**
 * Minimal Drive REST v3 client (read-only) built on Ktor.
 *
 * All calls go through [DriveCallExecutor] (token refresh + backoff) and a
 * semaphore that caps concurrent requests to stay well inside Drive quotas.
 */
class DriveApi(
    engineClient: HttpClient,
    private val executor: DriveCallExecutor,
    maxConcurrentRequests: Int = 4,
) {
    private val client = engineClient.config {
        expectSuccess = false
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
    private val permits = Semaphore(maxConcurrentRequests)

    /** Lists the direct children of a folder, following all pages. Folders first, then by name. */
    suspend fun listChildren(folderId: String): List<DriveItem> {
        val out = mutableListOf<DriveItem>()
        var pageToken: String? = null
        do {
            val page: FileListDto = call { token ->
                client.get("$BASE/files") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    parameter("q", "'${escape(folderId)}' in parents and trashed = false")
                    parameter("fields", LIST_FIELDS)
                    parameter("pageSize", 1000)
                    parameter("orderBy", "folder,name_natural")
                    parameter("supportsAllDrives", true)
                    parameter("includeItemsFromAllDrives", true)
                    if (pageToken != null) parameter("pageToken", pageToken)
                }
            }
            page.files.mapTo(out) { it.toDomain() }
            pageToken = page.nextPageToken
        } while (pageToken != null)
        return out.sortedWith(compareByDescending<DriveItem> { it.isFolder }.thenBy { it.name.lowercase() })
    }

    /** Finds a folder by exact name inside [parentId] ("root" = My Drive). */
    suspend fun findFolder(name: String, parentId: String = "root"): DriveItem? {
        val page: FileListDto = call { token ->
            client.get("$BASE/files") {
                header(HttpHeaders.Authorization, "Bearer $token")
                parameter(
                    "q",
                    "name = '${escape(name)}' and '${escape(parentId)}' in parents and " +
                        "mimeType = '${DriveItem.FOLDER_MIME}' and trashed = false",
                )
                parameter("fields", LIST_FIELDS)
                parameter("pageSize", 10)
                parameter("supportsAllDrives", true)
                parameter("includeItemsFromAllDrives", true)
            }
        }
        return page.files.firstOrNull()?.toDomain()
    }

    suspend fun getFile(fileId: String): DriveItem {
        val dto: FileDto = call { token ->
            client.get("$BASE/files/$fileId") {
                header(HttpHeaders.Authorization, "Bearer $token")
                parameter("fields", FILE_FIELDS)
                parameter("supportsAllDrives", true)
            }
        }
        return dto.toDomain()
    }

    /** Fetches a startPageToken for incremental Drive `changes.list` polling. */
    suspend fun getChangesStartPageToken(): String {
        val dto: StartPageTokenDto = call { token ->
            client.get("$BASE/changes/startPageToken") {
                header(HttpHeaders.Authorization, "Bearer $token")
                parameter("supportsAllDrives", true)
            }
        }
        return dto.startPageToken
    }

    /** Polls all Drive changes since [startPageToken]. */
    suspend fun listChanges(startPageToken: String): DriveChangesBatch {
        val parents = mutableMapOf<String, MutableSet<String>>()
        val changed = mutableSetOf<String>()
        val removed = mutableSetOf<String>()
        var pageToken: String? = startPageToken
        var newStartToken = startPageToken

        while (pageToken != null) {
            val page: ChangeListDto = call { token ->
                client.get("$BASE/changes") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    parameter("pageToken", pageToken)
                    parameter("pageSize", 1000)
                    parameter("includeItemsFromAllDrives", true)
                    parameter("supportsAllDrives", true)
                    parameter("fields", "nextPageToken,newStartPageToken,changes(fileId,removed,file($FILE_FIELDS,parents,trashed))")
                }
            }
            for (change in page.changes) {
                val id = change.fileId ?: change.file?.id ?: continue
                if (change.removed || change.file?.trashed == true) {
                    removed += id
                } else {
                    changed += id
                    parents.getOrPut(id) { mutableSetOf() }.addAll(change.file?.parents.orEmpty())
                }
            }
            if (page.newStartPageToken != null) {
                newStartToken = page.newStartPageToken
            }
            pageToken = page.nextPageToken
        }

        return DriveChangesBatch(
            newStartPageToken = newStartToken,
            changedFileIds = changed,
            removedFileIds = removed,
            parentsByFile = parents,
        )
    }

    private suspend inline fun <reified T> call(crossinline request: suspend (String) -> HttpResponse): T =
        permits.withPermit {
            executor.execute { token ->
                val response = request(token)
                if (!response.status.isSuccess()) {
                    val body = runCatching { response.bodyAsText() }.getOrNull()
                    throw DriveHttpException(
                        response.status.value,
                        DriveErrors.parseReason(body),
                        response.status.description,
                    )
                }
                response.body<T>()
            }
        }

    companion object {
        const val BASE = "https://www.googleapis.com/drive/v3"
        private const val FILE_FIELDS = "id,name,mimeType,size,modifiedTime,shortcutDetails(targetId,targetMimeType)"
        private const val LIST_FIELDS = "nextPageToken,files($FILE_FIELDS)"

        /** URL that streams the raw bytes; supports HTTP Range requests. */
        fun mediaUrl(fileId: String): String = "$BASE/files/$fileId?alt=media&supportsAllDrives=true"

        internal fun escape(value: String) = value.replace("\\", "\\\\").replace("'", "\\'")
    }
}

internal fun FileDto.toDomain(): DriveItem {
    val shortcut = shortcutDetails
    if (mimeType == DriveItem.SHORTCUT_MIME && shortcut?.targetId != null) {
        val targetMime = shortcut.targetMimeType ?: "application/octet-stream"
        return DriveItem(
            id = shortcut.targetId,
            name = name,
            mimeType = targetMime,
            size = null,
            modifiedTime = modifiedTime,
            isFolder = targetMime == DriveItem.FOLDER_MIME,
            viaShortcutId = id,
        )
    }
    return DriveItem(
        id = id,
        name = name,
        mimeType = mimeType,
        size = size?.toLongOrNull(),
        modifiedTime = modifiedTime,
        isFolder = mimeType == DriveItem.FOLDER_MIME,
    )
}
