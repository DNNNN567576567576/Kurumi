package app.kurumi.desktop.sync

import app.kurumi.core.auth.TokenProvider
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.lists.TitleLists
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.sync.DriveAppDataStore
import app.kurumi.core.sync.SyncManager
import app.kurumi.desktop.data.JsonTitleListStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The desktop Watchlist / Liked lists, persisted in `~/.kurumi/lists.json`. Create once per app. */
fun createDesktopTitleLists(): TitleLists = TitleLists(JsonTitleListStore())

/**
 * Sync for the desktop app. [tokenProvider] must carry drive.appdata (DesktopOAuth requests it).
 * Already watching local changes and with a first sync queued; the UI should call
 * `requestSync(0)` when the window regains focus and show [SyncManager.status].
 */
fun createDesktopSync(
    tokenProvider: TokenProvider,
    repository: LibraryRepository,
    titleLists: TitleLists,
    httpClient: HttpClient = HttpClient(OkHttp),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
): SyncManager = SyncManager(DriveAppDataStore(httpClient, DriveCallExecutor(tokenProvider)), repository, titleLists, scope).apply {
    watchLocalChanges()
    requestSync(0)
}
