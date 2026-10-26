package app.kurumi

import android.app.Application
import app.kurumi.auth.AuthViewModel
import app.kurumi.auth.GoogleDriveAuth
import app.kurumi.core.auth.TokenProvider
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.RetryPolicy
import app.kurumi.core.settings.LibrarySettings
import app.kurumi.core.ui.BrowserViewModel
import app.kurumi.data.PrefsLibrarySettings
import app.kurumi.player.DriveDataSource
import app.kurumi.player.DriveDataSourceFactory
import app.kurumi.player.PlayerViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

class KurumiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@KurumiApp)
            modules(appModule)
        }
    }
}

val appModule = module {
    single { GoogleDriveAuth(androidContext()) } bind TokenProvider::class
    single { HttpClient(OkHttp) }
    single { DriveCallExecutor(get()) }
    single { DriveApi(get(), get()) }
    single<LibrarySettings> { PrefsLibrarySettings(androidContext(), BuildConfig.DRIVE_ROOT_FOLDER) }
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
    viewModel { BrowserViewModel(get(), get()) }
    viewModel { params -> PlayerViewModel(androidApplication(), get(), params.get(0), params.get(1)) }
}
