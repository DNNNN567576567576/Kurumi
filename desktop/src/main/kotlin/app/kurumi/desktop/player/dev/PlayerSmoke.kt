package app.kurumi.desktop.player.dev

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.kurumi.core.model.PlaybackContext
import app.kurumi.desktop.player.LocalKurumiWindowState
import app.kurumi.desktop.player.LocalPlayerDeps
import app.kurumi.desktop.player.PlayRequest
import app.kurumi.desktop.player.PlayerDeps
import app.kurumi.desktop.player.PlayerPrefs
import app.kurumi.desktop.player.PlayerScreen
import app.kurumi.ui.theme.KurumiTheme

private const val SAMPLE = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"

/** Dev-only: plays a public sample through the real PlayerScreen with fake data. */
fun main() = application {
    val state = rememberWindowState(width = 1100.dp, height = 680.dp)
    val deps = PlayerDeps(
        loadContext = { id, title -> PlaybackContext(id, "movie:$id", title, 0L, emptyList(), null, null) },
        saveProgress = { _, _, _, _ -> },
        streamUrl = { SAMPLE },
        prefs = PlayerPrefs(),
    )
    Window(onCloseRequest = ::exitApplication, state = state, title = "Player smoke") {
        CompositionLocalProvider(LocalPlayerDeps provides deps, LocalKurumiWindowState provides state) {
            KurumiTheme { PlayerScreen(PlayRequest("smoke", "sample", "Big Buck Bunny", "S1E1")) { exitApplication() } }
        }
    }
}

