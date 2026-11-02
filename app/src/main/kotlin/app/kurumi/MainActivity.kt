package app.kurumi

import androidx.compose.ui.draw.alpha

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.SignInScreen
import app.kurumi.ui.SplashScreen
import app.kurumi.ui.browser.BrowserScreen
import app.kurumi.ui.details.DetailsScreen
import app.kurumi.ui.home.HomeScreen
import app.kurumi.ui.library.LibraryGridScreen
import app.kurumi.ui.player.PlayerScreen
import app.kurumi.ui.settings.SettingsScreen
import app.kurumi.ui.theme.AppBackdrop
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiGradient
import app.kurumi.ui.theme.KurumiPanelSolid
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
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
    val icon: Int,
) {
    HOME("home", "Home", R.drawable.px_home),
    LIBRARY("library", "Library", R.drawable.px_library),
    BROWSER("browser", "Folders", R.drawable.px_folder),
    SETTINGS("settings", "Settings", R.drawable.px_settings_cog),
}

private val topRoutes = TopDestination.entries.map { it.route }.toSet()

private fun isTop(route: String?) = route in topRoutes

// Tab switches cross-fade; drilling into details/player slides over the current screen.
private fun enterFor(from: String?, to: String?): EnterTransition =
    if (isTop(from) && isTop(to)) fadeIn(tween(180)) else slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(280))

private fun exitFor(from: String?, to: String?): ExitTransition =
    if (isTop(from) && isTop(to)) fadeOut(tween(120)) else slideOutHorizontally(tween(280)) { -it / 6 } + fadeOut(tween(200))

private fun popEnterFor(from: String?, to: String?): EnterTransition =
    if (isTop(from) && isTop(to)) fadeIn(tween(180)) else slideInHorizontally(tween(280)) { -it / 6 } + fadeIn(tween(280))

private fun popExitFor(from: String?, to: String?): ExitTransition =
    if (isTop(from) && isTop(to)) fadeOut(tween(120)) else slideOutHorizontally(tween(280)) { it / 4 } + fadeOut(tween(200))

@Composable
private fun KurumiNavHost(
    onSignOut: () -> Unit,
    libraryVm: LibraryViewModel = koinViewModel(),
) {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = isTop(currentRoute)

    AppBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (showBottomBar) {
                    GlassNavBar(
                        currentRoute = currentRoute,
                        onSelect = { dest ->
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp),
            ) {
                NavHost(
                    navController = nav,
                    startDestination = TopDestination.HOME.route,
                    enterTransition = { enterFor(initialState.destination.route, targetState.destination.route) },
                    exitTransition = { exitFor(initialState.destination.route, targetState.destination.route) },
                    popEnterTransition = { popEnterFor(initialState.destination.route, targetState.destination.route) },
                    popExitTransition = { popExitFor(initialState.destination.route, targetState.destination.route) },
                ) {
                    composable(TopDestination.HOME.route) {
                        HomeScreen(
                            vm = libraryVm,
                            onOpenDetails = { itemId -> nav.navigate("details/${Uri.encode(itemId)}") },
                            onPlay = { fileId, title ->
                                nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                            },
                            onOpenBrowser = { nav.navigate(TopDestination.BROWSER.route) },
                        )
                    }
                    composable(TopDestination.LIBRARY.route) {
                        LibraryGridScreen(
                            vm = libraryVm,
                            onOpenDetails = { itemId -> nav.navigate("details/${Uri.encode(itemId)}") },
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
}

/** Dark-violet bottom bar: thin top edge, selected tab sits in a soft gradient pill. */
@Composable
private fun GlassNavBar(currentRoute: String?, onSelect: (TopDestination) -> Unit) {
    Column(modifier = Modifier.background(KurumiPanelSolid)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(KurumiEdge),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            TopDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { if (!selected) onSelect(dest) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .width(58.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    KurumiGradient[0].copy(alpha = 0.55f),
                                                    KurumiGradient[1].copy(alpha = 0.35f),
                                                ),
                                            ),
                                        )
                                        .border(1.dp, KurumiGradient[1].copy(alpha = 0.6f), RoundedCornerShape(50))
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        PixelIcon(
                            painter = painterResource(dest.icon),
                            contentDescription = dest.label,
                            modifier = Modifier
                                .size(24.dp)
                                .then(if (selected) Modifier else Modifier.alpha60()),
                        )
                    }
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) KurumiText else KurumiTextDim,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

private fun Modifier.alpha60(): Modifier = this.then(Modifier.alpha(0.6f))
