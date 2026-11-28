package app.kurumi


import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import app.kurumi.ui.theme.LocalNavAnimatedVisibilityScope
import app.kurumi.ui.theme.LocalSharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import app.kurumi.ui.theme.AuroraBackground
import app.kurumi.ui.theme.CinemaOverlay
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.kurumi.auth.AuthState
import app.kurumi.auth.AuthViewModel
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.ui.SignInScreen
import app.kurumi.ui.SplashScreen
import app.kurumi.ui.browser.BrowserScreen
import app.kurumi.ui.details.DetailsScreen
import app.kurumi.ui.library.LibraryGridScreen
import app.kurumi.ui.player.PlayerScreen
import app.kurumi.ui.settings.SettingsScreen
import app.kurumi.ui.theme.AppBackdrop
import app.kurumi.ui.theme.KurumiTheme
import org.koin.androidx.compose.koinViewModel
import org.koin.android.ext.android.get
import app.kurumi.core.sync.SyncManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            KurumiTheme { KurumiRoot() }
        }
    }

    // app start and every return to the foreground pull changes from other devices
    override fun onStart() {
        super.onStart()
        get<SyncManager>().requestSync(0)
    }
}

@Composable
private fun KurumiRoot(authVm: AuthViewModel = koinViewModel()) {
    val auth by authVm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.fillMaxSize())
        when (val s = auth) {
            AuthState.Checking -> SplashScreen()
            is AuthState.NeedsSignIn -> SignInScreen(s, onSignIn = authVm::signIn, onConsentResult = authVm::onConsentResult)
            AuthState.SignedIn -> KurumiNavHost(onSignOut = authVm::signOut)
        }
        if (auth != AuthState.SignedIn) CinemaOverlay()
    }
}

private const val ROUTE_HOME = "home"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_BROWSER = "browser"

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun KurumiNavHost(
    onSignOut: () -> Unit,
    libraryVm: LibraryViewModel = koinViewModel(),
) {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    AppBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                SharedTransitionLayout {
                CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = nav,
                    startDestination = ROUTE_HOME,
                    enterTransition = { slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(280)) },
                    exitTransition = { slideOutHorizontally(tween(280)) { -it / 6 } + fadeOut(tween(200)) },
                    popEnterTransition = { slideInHorizontally(tween(280)) { -it / 6 } + fadeIn(tween(280)) },
                    popExitTransition = { slideOutHorizontally(tween(280)) { it / 4 } + fadeOut(tween(200)) },
                ) {
                    composable(ROUTE_HOME) {
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        LibraryGridScreen(
                            vm = libraryVm,
                            onOpenDetails = { itemId -> nav.navigate("details/${Uri.encode(itemId)}") },
                            onPlay = { fileId, title ->
                                nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                            },
                            onOpenSettings = { nav.navigate(ROUTE_SETTINGS) },
                            onSignOut = onSignOut,
                        )
                        }
                    }
                    composable(ROUTE_BROWSER) {
                        BrowserScreen(
                            onPlay = { item ->
                                nav.navigate("player/${Uri.encode(item.id)}?title=${Uri.encode(item.name)}")
                            },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            onOpenBrowser = { nav.navigate(ROUTE_BROWSER) },
                            onBack = { nav.popBackStack() },
                            onSignOut = onSignOut,
                        )
                    }
                    composable(
                        "details/{itemId}",
                        arguments = listOf(navArgument("itemId") { type = NavType.StringType }),
                    ) { entry ->
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        DetailsScreen(
                            itemId = entry.arguments?.getString("itemId").orEmpty(),
                            onPlay = { fileId, title ->
                                nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                            },
                            onBack = { nav.popBackStack() },
                        )
                        }
                    }
                    composable(
                        "player/{fileId}?title={title}",
                        arguments = listOf(
                            navArgument("fileId") { type = NavType.StringType },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        PlayerScreen(
                            fileId = entry.arguments?.getString("fileId").orEmpty(),
                            title = entry.arguments?.getString("title").orEmpty(),
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
                }
                }
                // scanlines/vignette would darken video, so the player stays clean
                if (currentRoute?.startsWith("player") != true) CinemaOverlay()
            }
        }
    }
}
