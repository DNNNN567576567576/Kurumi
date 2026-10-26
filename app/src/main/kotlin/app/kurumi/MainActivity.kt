package app.kurumi

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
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
import app.kurumi.ui.home.HomeScreen
import app.kurumi.ui.library.LibraryGridScreen
import app.kurumi.ui.player.PlayerScreen
import app.kurumi.ui.settings.SettingsScreen
import app.kurumi.ui.theme.KurumiTheme
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            KurumiTheme { KurumiRoot() }
        }
    }
}

@Composable
private fun KurumiRoot(authVm: AuthViewModel = koinViewModel()) {
    val auth by authVm.state.collectAsStateWithLifecycle()
    when (val s = auth) {
        AuthState.Checking -> SplashScreen()
        is AuthState.NeedsSignIn -> SignInScreen(s, onSignIn = authVm::signIn, onConsentResult = authVm::onConsentResult)
        AuthState.SignedIn -> KurumiNavHost(onSignOut = authVm::signOut)
    }
}

private enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Filled.Home),
    LIBRARY("library", "Library", Icons.Filled.VideoLibrary),
    BROWSER("browser", "Folders", Icons.Filled.FolderOpen),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

@Composable
private fun KurumiNavHost(
    onSignOut: () -> Unit,
    libraryVm: LibraryViewModel = koinViewModel(),
) {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopDestination.entries.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    TopDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    nav.navigate(dest.route) {
                                        popUpTo(nav.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else innerPadding.calculateBottomPadding() * 0),
        ) {
            NavHost(navController = nav, startDestination = TopDestination.HOME.route) {
                composable(TopDestination.HOME.route) {
                    HomeScreen(
                        vm = libraryVm,
                        onOpenDetails = { itemId ->
                            nav.navigate("details/${Uri.encode(itemId)}")
                        },
                        onPlay = { fileId, title ->
                            nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                        },
                        onOpenBrowser = {
                            nav.navigate(TopDestination.BROWSER.route)
                        },
                    )
                }
                composable(TopDestination.LIBRARY.route) {
                    LibraryGridScreen(
                        vm = libraryVm,
                        onOpenDetails = { itemId ->
                            nav.navigate("details/${Uri.encode(itemId)}")
                        },
                    )
                }
                composable(TopDestination.BROWSER.route) {
                    BrowserScreen(
                        onPlay = { item ->
                            nav.navigate("player/${Uri.encode(item.id)}?title=${Uri.encode(item.name)}")
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(TopDestination.SETTINGS.route) {
                    SettingsScreen(
                        onOpenBrowser = { nav.navigate(TopDestination.BROWSER.route) },
                        onSignOut = onSignOut,
                    )
                }
                composable(
                    "details/{itemId}",
                    arguments = listOf(navArgument("itemId") { type = NavType.StringType }),
                ) { entry ->
                    DetailsScreen(
                        itemId = entry.arguments?.getString("itemId").orEmpty(),
                        onPlay = { fileId, title ->
                            nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                        },
                        onBack = { nav.popBackStack() },
                    )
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
}
