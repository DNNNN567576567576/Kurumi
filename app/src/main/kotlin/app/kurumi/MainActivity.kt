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
import androidx.compose.ui.draw.shadow
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiChipSelected
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiGlowViolet
import app.kurumi.ui.theme.KurumiPanelSolid
import app.kurumi.ui.theme.AuroraBackground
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
import app.kurumi.ui.theme.KurumiInactive
import app.kurumi.ui.theme.KurumiRed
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
    Box(Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.fillMaxSize())
        when (val s = auth) {
            AuthState.Checking -> SplashScreen()
            is AuthState.NeedsSignIn -> SignInScreen(s, onSignIn = authVm::signIn, onConsentResult = authVm::onConsentResult)
            AuthState.SignedIn -> KurumiNavHost(onSignOut = authVm::signOut)
        }
    }
}

private enum class TopDestination(
    val route: String,
    val label: String,
    val icon: Int,
    val selectedIcon: Int,
) {
    HOME("home", "Home", R.drawable.px_home, R.drawable.px_home_selected),
    LIBRARY("library", "Library", R.drawable.px_library, R.drawable.px_library_selected),
    BROWSER("browser", "Folders", R.drawable.px_folder, R.drawable.px_folder_selected),
    SETTINGS("settings", "Settings", R.drawable.px_settings_cog, R.drawable.px_settings_cog_selected),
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

@OptIn(ExperimentalSharedTransitionApi::class)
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
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                SharedTransitionLayout {
                CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = nav,
                    startDestination = TopDestination.HOME.route,
                    enterTransition = { enterFor(initialState.destination.route, targetState.destination.route) },
                    exitTransition = { exitFor(initialState.destination.route, targetState.destination.route) },
                    popEnterTransition = { popEnterFor(initialState.destination.route, targetState.destination.route) },
                    popExitTransition = { popExitFor(initialState.destination.route, targetState.destination.route) },
                ) {
                    composable(TopDestination.HOME.route) {
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        HomeScreen(
                            vm = libraryVm,
                            onOpenDetails = { itemId -> nav.navigate("details/${Uri.encode(itemId)}") },
                            onPlay = { fileId, title ->
                                nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                            },
                            onOpenBrowser = { nav.navigate(TopDestination.BROWSER.route) },
                        )
                        }
                    }
                    composable(TopDestination.LIBRARY.route) {
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                        LibraryGridScreen(
                            vm = libraryVm,
                            onOpenDetails = { itemId -> nav.navigate("details/${Uri.encode(itemId)}") },
                        )
                        }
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
                if (showBottomBar) {
                    // fades scrolling content out around the floating bar so titles don't peek above/below it
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to KurumiBg.copy(alpha = 0.92f), 1f to KurumiBg))
                            .navigationBarsPadding()
                            .height(120.dp),
                    )
                    GlassNavBar(
                        currentRoute = currentRoute,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        onSelect = { dest ->
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Floating glass pill; selected tab gets a soft white pill behind its icon. */
@Composable
private fun GlassNavBar(currentRoute: String?, modifier: Modifier = Modifier, onSelect: (TopDestination) -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(12.dp, shape, spotColor = Color(0xFF7C3AED), ambientColor = Color(0xFF7C3AED))
            .clip(shape)
            // no backdrop blur available, so the fill has to hide what scrolls underneath
            .background(KurumiPanelSolid.copy(alpha = 0.97f))
            .border(1.dp, KurumiGlowViolet.copy(alpha = 0.3f), shape),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopDestination.entries.forEach { dest ->
            val selected = currentRoute == dest.route
            val tint = if (selected) MaterialTheme.colorScheme.primary else KurumiInactive
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { if (!selected) onSelect(dest) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val pill = RoundedCornerShape(999.dp)
                Box(
                    Modifier
                        .then(if (selected) Modifier.shadow(10.dp, pill, spotColor = KurumiGlowViolet, ambientColor = KurumiGlowViolet) else Modifier)
                        .clip(pill)
                        .background(if (selected) KurumiChipSelected else Color.Transparent)
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    PixelIcon(
                        painter = painterResource(if (selected) dest.selectedIcon else dest.icon),
                        contentDescription = dest.label,
                        modifier = Modifier.size(24.dp),
                        tint = tint,
                    )
                }
                Text(
                    text = dest.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = tint,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
