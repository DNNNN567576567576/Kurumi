package app.kurumi

import android.app.Application
import androidx.room.Room
import app.kurumi.auth.AuthViewModel
import app.kurumi.auth.GoogleDriveAuth
import app.kurumi.core.auth.TokenProvider
import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.RetryPolicy
import app.kurumi.core.metadata.AniListClient
import app.kurumi.core.metadata.MetadataService
import app.kurumi.core.metadata.PublicFallbackClient
import app.kurumi.core.metadata.TmdbClient
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.settings.LibrarySettings
import app.kurumi.core.sync.DriveAppDataStore
import app.kurumi.core.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.kurumi.core.ui.BrowserViewModel
import app.kurumi.core.ui.DetailsViewModel
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.core.ui.SettingsViewModel
import app.kurumi.data.PrefsLibrarySettings
import app.kurumi.data.db.KurumiDatabase
import app.kurumi.data.db.RoomLibraryLocalDataSource
import app.kurumi.player.DriveDataSource
import app.kurumi.player.DriveDataSourceFactory
import app.kurumi.player.PlayerViewModel
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

class KurumiApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@KurumiApp)
            modules(appModule)
        }
        Thread { cacheDir.resolve("image_cache").deleteRecursively() }.start() // leftover Coil 2 disk cache
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache_v3")) // Coil 3 cache; the old Coil 2 "image_cache" dir is dropped in onCreate
                    .maxSizeBytes(2L * 1024 * 1024 * 1024) // posters are small; effectively "as much as needed"
                    .build()
            }
            .crossfade(250)
            .build()
}

val appModule = module {
    single { GoogleDriveAuth(androidContext()) } bind TokenProvider::class
    single {
        val ctx = androidContext()
        app.kurumi.core.lists.TitleLists(
            store = app.kurumi.data.PrefsTitleListStore(ctx),
            // first launch only: seed the watchlist from the bundled list
            seed = {
                ctx.resources.openRawResource(R.raw.watchlist).bufferedReader().useLines { lines ->
                    lines.map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotEmpty() }.toList()
                }
            },
        )
    }
    single { HttpClient(OkHttp) }
    single { DriveCallExecutor(get()) }
    single { DriveApi(get(), get()) }
    single<LibrarySettings> {
        PrefsLibrarySettings(
            context = androidContext(),
            rootFolderName = BuildConfig.DRIVE_ROOT_FOLDER,
            defaultTmdbToken = BuildConfig.TMDB_READ_TOKEN,
        )
    }

    single {
        val settings = get<LibrarySettings>()
        TmdbClient(
            engineClient = get(),
            tokenProvider = { settings.tmdbToken.value },
            languageProvider = { settings.metadataLanguage.value },
        )
    }
    single { AniListClient(get()) }
    single { PublicFallbackClient(get()) }
    single { MetadataService(get(), get(), get()) }

    single {
        Room.databaseBuilder(
            androidContext(),
            KurumiDatabase::class.java,
            "kurumi.db",
        )
            .addMigrations(KurumiDatabase.MIGRATION_2_3)
            // only the pre-release v1 schema has no migration path; never wipe v2+ (watch progress)
            .fallbackToDestructiveMigrationFrom(1)
            .build()
    }
    single { get<KurumiDatabase>().libraryDao() }
    single<LibraryLocalDataSource> { RoomLibraryLocalDataSource(get()) }
    single { LibraryRepository(get(), get(), get(), BuildConfig.DRIVE_ROOT_FOLDER,
        scanHints = app.kurumi.core.repository.ScanHints(androidContext().cacheDir.resolve("drive-index"))) }

    single {
        // Streaming uses a shorter backoff so the player doesn't hang for long.
        DriveDataSourceFactory(
            DriveCallExecutor(
                tokens = get(),
                policy = RetryPolicy(maxTransientRetries = 3, initialDelayMs = 1_000, maxDelayMs = 8_000),
                classify = DriveDataSource::classify,
            ),
        )
    }

    single {
        SyncManager(
            remote = DriveAppDataStore(get(), DriveCallExecutor(get<GoogleDriveAuth>().syncTokens)),
            repository = get(),
            titleLists = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        ).also { it.watchLocalChanges() }
    }

    viewModel { AuthViewModel(get(), get()) }
    viewModel { LibraryViewModel(get()) }
    viewModel { params -> DetailsViewModel(params.get(0), get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { BrowserViewModel(get(), get(), get()) }
    viewModel { params -> PlayerViewModel(androidApplication(), get(), get(), params.get(0), params.get(1)) }
}
