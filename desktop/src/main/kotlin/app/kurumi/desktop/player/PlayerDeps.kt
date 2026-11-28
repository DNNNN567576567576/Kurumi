package app.kurumi.desktop.player

import androidx.compose.runtime.staticCompositionLocalOf
import app.kurumi.core.model.PlaybackContext
import app.kurumi.core.repository.LibraryRepository

/** Everything [PlayerScreen] needs from the app. Main provides it once via [LocalPlayerDeps]. */
class PlayerDeps(
    val loadContext: suspend (fileId: String, fallbackTitle: String) -> PlaybackContext,
    val saveProgress: suspend (fileId: String, itemId: String, positionMs: Long, durationMs: Long) -> Unit,
    val streamUrl: (fileId: String) -> String,
    val prefs: PlayerPrefs = PlayerPrefs(),
) {
    constructor(repository: LibraryRepository, proxy: LocalDriveStreamProxy) : this(
        loadContext = { id, title -> repository.getPlaybackContext(id, title) },
        saveProgress = { id, item, pos, dur -> repository.saveWatchProgress(id, item, pos, dur) },
        streamUrl = proxy::streamUrl,
    )
}

val LocalPlayerDeps = staticCompositionLocalOf<PlayerDeps?> { null }

/** Speed and subtitle memory, like the phone's `player_prefs`. */
class PlayerPrefs {
    private val node = java.util.prefs.Preferences.userRoot().node("app/kurumi/player")
    var speed: Float
        get() = node.getFloat("speed", 1f).coerceIn(0.25f, 3f)
        set(v) { node.putFloat("speed", v) }
    var subsOn: Boolean
        get() = node.getBoolean("subs_on", true)
        set(v) { node.putBoolean("subs_on", v) }
    var subsLang: String?
        get() = node.get("subs_lang", null)
        set(v) { if (v == null) node.remove("subs_lang") else node.put("subs_lang", v) }
    var volume: Int
        get() = node.getInt("volume", 80).coerceIn(0, 100)
        set(v) { node.putInt("volume", v) }
}
