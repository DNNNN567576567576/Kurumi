package app.kurumi.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.DarkDefaultContextMenuRepresentation
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.kurumi.desktop.player.LocalKurumiWindowState
import app.kurumi.desktop.player.LocalPlayerDeps
import app.kurumi.desktop.player.PlayerScreen
import app.kurumi.desktop.ui.BrowserScreen
import app.kurumi.desktop.ui.CollectionsScreen
import app.kurumi.desktop.ui.DetailsScreen
import app.kurumi.desktop.ui.HomeScreen
import app.kurumi.desktop.ui.ImdbScreen
import app.kurumi.desktop.ui.Navigator
import app.kurumi.desktop.ui.Screen
import app.kurumi.desktop.ui.SettingsScreen
import app.kurumi.desktop.ui.SignInGate
import app.kurumi.ui.theme.AuroraBackground
import app.kurumi.ui.theme.CinemaOverlay
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiTheme
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import java.awt.Dimension
import java.io.File

fun main(args: Array<String>) {
    if(args.size == 2 && args[0] == "--manage-helper") {
        LocalHelper.valueOf(args[1]).supervise()
        return
    }
    openDesktop()
}

private fun openDesktop() = application {
    val graph = remember { AppGraph() }
    DisposableEffect(Unit) { onDispose { graph.close() } }
    val nav = remember { Navigator() }
    val windowState = rememberWindowState(size = DpSize(1360.dp, 860.dp), position = WindowPosition.Aligned(Alignment.Center))
    val appIcon = remember { useResource("kurumi.png") { loadImageBitmap(it) }.let(::BitmapPainter) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Kurumi",
        state = windowState,
        icon = appIcon,
        // Ctrl+F reaches Home even while a text field has focus
        onPreviewKeyEvent = { e ->
            if (e.type == KeyEventType.KeyDown && e.isCtrlPressed && e.key == Key.F && nav.top is Screen.Home) {
                nav.searchSignal++
                true
            } else false
        },
        // Esc goes back, unless the player (which owns Esc for leaving fullscreen) is on top
        onKeyEvent = { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape && nav.top !is Screen.Player && nav.stack.size > 1) {
                nav.back()
                true
            } else false
        },
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(960, 640) }
        DisposableEffect(window) {
            val l = object : java.awt.event.WindowAdapter() {
                override fun windowGainedFocus(e: java.awt.event.WindowEvent?) {
                    if (graph.auth.currentAccount.value != null) graph.sync.requestSync(0)
                }
            }
            window.addWindowFocusListener(l)
            onDispose { window.removeWindowFocusListener(l) }
        }
        setSingletonImageLoaderFactory { ctx ->
            ImageLoader.Builder(ctx)
                .components { add(KtorNetworkFetcherFactory()) }
                .memoryCache { MemoryCache.Builder().maxSizePercent(ctx, 0.25).build() }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(System.getProperty("user.home"), ".kurumi/image-cache").toOkioPath())
                        .maxSizeBytes(1024L * 1024 * 1024)
                        .build()
                }
                .crossfade(250)
                .build()
        }
        CompositionLocalProvider(
            LocalKurumiWindowState provides windowState,
            LocalPlayerDeps provides graph.playerDeps,
            LocalContextMenuRepresentation provides darkContextMenu,
        ) {
            KurumiTheme { KurumiRoot(graph, nav) }
        }
    }
}

private val darkContextMenu: ContextMenuRepresentation = DarkDefaultContextMenuRepresentation

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun KurumiRoot(graph: AppGraph, nav: Navigator) {
    val account by graph.auth.currentAccount.collectAsState()
    val devToken = remember { !System.getenv("KURUMI_DRIVE_TOKEN").isNullOrBlank() } // dev bypass of the sign-in gate
    Box(
        Modifier.fillMaxSize().background(KurumiBg).onPointerEvent(PointerEventType.Press) {
            if (it.button == PointerButton.Back) nav.back()
        },
    ) {
        AuroraBackground(Modifier.fillMaxSize())
        if (account == null && !devToken) {
            SignInGate(graph.auth)
            CinemaOverlay()
        } else {
            // first touch creates the sync manager (watches changes, queues a first sync)
            LaunchedEffect(Unit) { graph.sync }
            AppNav(graph, nav)
        }
    }
}

@Composable
private fun AppNav(graph: AppGraph, nav: Navigator) {
    // hoisted so Home keeps its scroll position and already-played entrances after visiting Details
    val gridState = rememberLazyGridState()
    val seen = remember { mutableSetOf<String>() }
    val top = nav.top

    AnimatedContent(
        targetState = top,
        contentKey = { if (it is Screen.Collections) "collections" else it },
        transitionSpec = {
            val player = targetState is Screen.Player || initialState is Screen.Player
            val dur = 280
            when {
                player -> fadeIn(tween(200)) togetherWith fadeOut(tween(200)) // keep the video surface from sliding
                nav.pushing -> (slideInHorizontally(tween(dur)) { it / 4 } + fadeIn(tween(dur))) togetherWith
                    (slideOutHorizontally(tween(dur)) { -it / 6 } + fadeOut(tween(200)))
                else -> (slideInHorizontally(tween(dur)) { -it / 6 } + fadeIn(tween(dur))) togetherWith
                    (slideOutHorizontally(tween(dur)) { it / 4 } + fadeOut(tween(200)))
            }
        },
        label = "nav",
    ) { screen ->
        when (screen) {
            Screen.Home -> HomeScreen(graph, nav, gridState, seen)
            is Screen.Details -> DetailsScreen(graph, nav, screen.itemId)
            Screen.Settings -> SettingsScreen(graph, nav)
            Screen.Folders -> BrowserScreen(graph, nav)
            is Screen.Imdb -> ImdbScreen(graph, nav, screen)
            is Screen.Collections -> CollectionsScreen(graph, nav, screen.shelf)
            is Screen.Player -> PlayerScreen(screen.request, onBack = { nav.pop() })
        }
    }
    // scanlines/vignette would darken video, so the player stays clean
    if (top !is Screen.Player) CinemaOverlay()
}
