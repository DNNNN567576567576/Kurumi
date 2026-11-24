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
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

class KurumiApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@KurumiApp)
            modules(appModule)
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(2L * 1024 * 1024 * 1024) // posters are small; effectively "as much as needed"
                    .build()
            }
            .crossfade(250)
            .build()
}

val appModule = module {
    single { GoogleDriveAuth(androidContext()) } bind TokenProvider::class
    single { app.kurumi.data.TitleLists(androidContext()) }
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
        ).fallbackToDestructiveMigration().build()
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

    viewModel { AuthViewModel(get()) }
    viewModel { LibraryViewModel(get()) }
    viewModel { params -> DetailsViewModel(params.get(0), get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { BrowserViewModel(get(), get(), get()) }
    viewModel { params -> PlayerViewModel(androidApplication(), get(), get(), params.get(0), params.get(1)) }
}
