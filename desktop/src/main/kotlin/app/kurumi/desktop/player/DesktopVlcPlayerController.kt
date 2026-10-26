package app.kurumi.desktop.player

import app.kurumi.core.repository.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import java.awt.Desktop
import java.net.URI

data class DesktopPlayerState(
    val driveFileId: String = "",
    val mediaItemId: String = "",
    val title: String = "",
    val streamUrl: String = "",
    val vlcAvailable: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
)

/**
 * Wraps `vlcj` ([EmbeddedMediaPlayerComponent]) for native Windows/Desktop video playback
 * via [LocalDriveStreamProxy], and syncs watch progress back to [LibraryRepository].
 */
class DesktopVlcPlayerController(
    private val proxy: LocalDriveStreamProxy,
    private val repository: LibraryRepository,
) : AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(DesktopPlayerState())
    val state: StateFlow<DesktopPlayerState> = _state.asStateFlow()

    val mediaPlayerComponent: EmbeddedMediaPlayerComponent? = runCatching {
        val discovered = NativeDiscovery().discover()
        if (discovered) {
            EmbeddedMediaPlayerComponent().apply {
                mediaPlayer().events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                    override fun playing(mediaPlayer: MediaPlayer) {
                        _state.update { it.copy(isPlaying = true, error = null) }
                    }

                    override fun paused(mediaPlayer: MediaPlayer) {
                        _state.update { it.copy(isPlaying = false) }
                        persistProgress()
                    }

                    override fun finished(mediaPlayer: MediaPlayer) {
                        _state.update { it.copy(isPlaying = false) }
                        persistProgress()
                    }

                    override fun error(mediaPlayer: MediaPlayer) {
                        _state.update { it.copy(isPlaying = false, error = "libVLC playback error") }
                    }
                })
            }
        } else {
            null
        }
    }.getOrNull()

    init {
        _state.update { it.copy(vlcAvailable = mediaPlayerComponent != null) }
    }

    fun play(driveFileId: String, fallbackTitle: String) {
        scope.launch {
            val ctx = repository.getPlaybackContext(driveFileId, fallbackTitle)
            val url = proxy.streamUrl(driveFileId)
            _state.update {
                it.copy(
                    driveFileId = driveFileId,
                    mediaItemId = ctx.mediaItemId,
                    title = ctx.displayTitle,
                    streamUrl = url,
                    positionMs = ctx.resumePositionMs,
                    error = null,
                )
            }

            val comp = mediaPlayerComponent
            if (comp != null) {
                val options = buildList {
                    if (ctx.resumePositionMs > 0L) {
                        add(":start-time=${ctx.resumePositionMs / 1000L}")
                    }
                }.toTypedArray()
                comp.mediaPlayer().media().play(url, *options)
                startTicker()
            }
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayerComponent?.mediaPlayer() ?: return
        if (mp.status().isPlaying) {
            mp.controls().pause()
        } else {
            mp.controls().play()
        }
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayerComponent?.mediaPlayer() ?: return
        mp.controls().setTime(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        persistProgress()
    }

    fun openInExternalPlayer() {
        val url = _state.value.streamUrl.ifBlank { return }
        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI(url))
            }
        }
    }

    private fun startTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var ticks = 0
            while (isActive) {
                val mp = mediaPlayerComponent?.mediaPlayer()
                if (mp != null && mp.status().isPlaying) {
                    val pos = mp.status().time().coerceAtLeast(0L)
                    val dur = mp.media().info()?.duration()?.coerceAtLeast(0L) ?: 0L
                    _state.update { it.copy(positionMs = pos, durationMs = dur, isPlaying = true) }
                    ticks++
                    if (ticks % 20 == 0) {
                        persistProgress()
                    }
                }
                delay(500L)
            }
        }
    }

    fun persistProgress() {
        val s = _state.value
        if (s.driveFileId.isBlank() || s.durationMs <= 0L) return
        scope.launch {
            repository.saveWatchProgress(
                driveFileId = s.driveFileId,
                mediaItemId = s.mediaItemId.ifBlank { "movie:${s.driveFileId}" },
                positionMs = s.positionMs,
                durationMs = s.durationMs,
            )
        }
    }

    override fun close() {
        progressJob?.cancel()
        persistProgress()
        runCatching { mediaPlayerComponent?.release() }
    }
}
