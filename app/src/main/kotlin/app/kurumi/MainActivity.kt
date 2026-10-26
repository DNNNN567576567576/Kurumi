package app.kurumi

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.kurumi.auth.AuthState
import app.kurumi.auth.AuthViewModel
import app.kurumi.ui.SignInScreen
import app.kurumi.ui.SplashScreen
import app.kurumi.ui.browser.BrowserScreen
import app.kurumi.ui.library.LibraryScreen
import app.kurumi.ui.player.PlayerScreen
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
        AuthState.SignedIn -> KurumiNavHost()
    }
}

@Composable
private fun KurumiNavHost() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "library") {
        composable("library") {
            LibraryScreen(
                onPlay = { fileId, title ->
                    nav.navigate("player/${Uri.encode(fileId)}?title=${Uri.encode(title)}")
                },
                onOpenBrowser = {
                    nav.navigate("browser")
                },
            )
        }
        composable("browser") {
            BrowserScreen(
                onPlay = { item ->
                    nav.navigate("player/${Uri.encode(item.id)}?title=${Uri.encode(item.name)}")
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
