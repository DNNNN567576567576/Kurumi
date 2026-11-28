package app.kurumi.desktop

import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.metadata.AniListClient
import app.kurumi.core.metadata.MetadataService
import app.kurumi.core.metadata.PublicFallbackClient
import app.kurumi.core.metadata.TmdbClient
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.repository.ScanHints
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.core.ui.SettingsViewModel
import app.kurumi.desktop.auth.DesktopTokenProvider
import app.kurumi.desktop.data.JsonLibraryLocalDataSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import app.kurumi.desktop.player.LocalDriveStreamProxy
import app.kurumi.desktop.player.PlayerDeps
import app.kurumi.desktop.sync.createDesktopSync
import app.kurumi.desktop.sync.createDesktopTitleLists
import java.io.File


/** Everything the desktop UI needs, built once in [main]. */
class AppGraph : AutoCloseable {
    val localStore = JsonLibraryLocalDataSource()
    val auth = DesktopTokenProvider()
    val http = HttpClient(OkHttp)
    val drive = DriveApi(http, DriveCallExecutor(auth.tokenProvider))
    val fallback = PublicFallbackClient(http)
    val repository = LibraryRepository(
        drive = drive,
        local = localStore,
        metadata = MetadataService(
            tmdb = TmdbClient(
                engineClient = http,
                tokenProvider = { localStore.tmdbToken.value },
                languageProvider = { localStore.metadataLanguage.value },
            ),
            anilist = AniListClient(http),
            fallback = fallback,
        ),
        defaultRootFolderName = localStore.rootFolderName,
        scanHints = ScanHints(File(System.getProperty("user.home"), ".kurumi/drive-index")),
    )
    val lists = createDesktopTitleLists()
    val streamProxy = LocalDriveStreamProxy(auth.tokenProvider)
    val playerDeps = PlayerDeps(repository, streamProxy)
    /** Only touch after sign-in: it needs the token provider and starts syncing immediately. */
    val sync by lazy { createDesktopSync(auth.tokenProvider, repository, lists, http) }
    // lazy: their init talks to Drive, which needs a signed-in account
    val libraryVm by lazy { LibraryViewModel(repository) }
    val settingsVm by lazy { SettingsViewModel(repository, localStore) }

    fun newDetails(itemId: String) = app.kurumi.core.ui.DetailsViewModel(itemId, repository)

    override fun close() { streamProxy.close(); http.close() }
}
