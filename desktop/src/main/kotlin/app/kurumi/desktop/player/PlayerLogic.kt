package app.kurumi.desktop.player

import androidx.compose.ui.input.key.Key
import kotlin.math.ceil

/** Same threshold as LibraryRepository.COMPLETED_THRESHOLD (saves mark completed past this). */
const val COMPLETED_THRESHOLD = 0.92
const val MIN_RESUME_MS = 10_000L
const val UP_NEXT_WINDOW_MS = 30_000L
const val UP_NEXT_COUNTDOWN_SEC = 10
val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** "01:12:04" (always hours, to match the "01:12:04 / 01:58:00" display). */
fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L)) / 1000
    return "%02d:%02d:%02d".format(total / 3600, total % 3600 / 60, total % 60)
}

fun isCompleted(positionMs: Long, durationMs: Long): Boolean =
    durationMs > 0 && positionMs.toDouble() / durationMs >= COMPLETED_THRESHOLD

/** Resume only past the first 10s; the repository already returns 0 for completed items. */
fun resumeStartMs(savedMs: Long): Long = if (savedMs > MIN_RESUME_MS) savedMs else 0L

/** Seconds shown on the "Up next" card, or null when it should be hidden. Capped at 10, reaches 0 at the end. */
fun upNextSeconds(positionMs: Long, durationMs: Long, hasNext: Boolean, dismissed: Boolean): Int? {
    if (!hasNext || dismissed || durationMs <= UP_NEXT_WINDOW_MS * 2) return null
    val remaining = durationMs - positionMs
    if (remaining > UP_NEXT_WINDOW_MS) return null
    return ceil(remaining.coerceAtLeast(0L) / 1000.0).toInt().coerceAtMost(UP_NEXT_COUNTDOWN_SEC)
}

fun stepSpeed(current: Float, dir: Int): Float {
    val idx = SPEEDS.indexOfFirst { it >= current - 0.001f }.let { if (it < 0) SPEEDS.lastIndex else it }
    return SPEEDS[(idx + dir).coerceIn(0, SPEEDS.lastIndex)]
}

fun speedLabel(speed: Float): String = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

/** Subtitle cycle: off -> first track -> ... -> last -> off. Ids are VLC ids; [currentId] null/-1 = off. */
fun nextSubtitleId(trackIds: List<Int>, currentId: Int?): Int? {
    if (trackIds.isEmpty()) return null
    val i = trackIds.indexOf(currentId)
    return if (i < 0) trackIds.first() else trackIds.getOrNull(i + 1)
}

fun seekFraction(x: Float, width: Float): Float = if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

enum class PlayerAction {
    TogglePlay, SeekBack, SeekForward, VolumeUp, VolumeDown, ToggleMute,
    ToggleFullscreen, Escape, NextEpisode, CycleSubtitles, SpeedDown, SpeedUp,
}

fun playerActionFor(key: Key, shift: Boolean): PlayerAction? = when {
    shift && key == Key.Comma -> PlayerAction.SpeedDown
    shift && key == Key.Period -> PlayerAction.SpeedUp
    key == Key.Spacebar || key == Key.K -> PlayerAction.TogglePlay
    key == Key.DirectionLeft || key == Key.J -> PlayerAction.SeekBack
    key == Key.DirectionRight || key == Key.L -> PlayerAction.SeekForward
    key == Key.DirectionUp -> PlayerAction.VolumeUp
    key == Key.DirectionDown -> PlayerAction.VolumeDown
    key == Key.M -> PlayerAction.ToggleMute
    key == Key.F -> PlayerAction.ToggleFullscreen
    key == Key.Escape -> PlayerAction.Escape
    key == Key.N -> PlayerAction.NextEpisode
    key == Key.S -> PlayerAction.CycleSubtitles
    else -> null
}
