package app.kurumi.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.kurumi.core.model.EpisodeItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.media.MediaSlaveType
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.Locale

data class TrackItem(val id: Int, val label: String, val selected: Boolean)

enum class Phase { Loading, Ready, NoVlc, Error }

data class UpNext(val label: String, val seconds: Int)

data class PlayerUiState(
    val phase: Phase = Phase.Loading,
    val title: String = "",
    val episodeLabel: String? = null,
    val isPlaying: Boolean = false,
    val buffering: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val volume: Int = 80,
    val muted: Boolean = false,
    val audioTracks: List<TrackItem> = emptyList(),
    val subtitleTracks: List<TrackItem> = emptyList(),
    val resumeChipMs: Long? = null,
    val upNext: UpNext? = null,
    val error: String? = null,
    val streamUrl: String = "",
) {
    val subtitlesOff get() = subtitleTracks.none { it.selected }
}

/** One libVLC factory for the whole app; creating one per video would leak plugin state. */
private object Vlc {
    val factory: MediaPlayerFactory? by lazy {
        runCatching { if (NativeDiscovery().discover()) MediaPlayerFactory("--no-video-title-show", "--quiet") else null }.getOrNull()
    }
}

/**
 * Plays through vlcj with direct rendering (RV32 frames -> Skia image) so Compose can draw controls
 * over the video; a SwingPanel would always sit on top of Compose on Windows.
 */
class DesktopPlayerViewModel(private val deps: PlayerDeps, initialTitle: String, initialLabel: String?) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(PlayerUiState(title = initialTitle, episodeLabel = initialLabel))
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** Latest decoded video frame; null until the first one arrives. */
    var frame by mutableStateOf<ImageBitmap?>(null)
        private set

    private var player: EmbeddedMediaPlayer? = null
    private var fileId = ""
    private var itemId = ""
    private var nextEpisode: EpisodeItem? = null
    private var nextTitle: String? = null
    private var upNextDismissed = false
    private var ended = false
    private var currentUrl = ""
    private var loadJob: Job? = null
    private var trackJob: Job? = null
    private val shutdownHook = Thread { saveBlocking() }
    private val recent = ArrayDeque<Image>() // closed a few frames late so the UI never draws a freed image
    private var frameBytes = ByteArray(0)

    private val listener = object : MediaPlayerEventAdapter() {
        override fun playing(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(isPlaying = true, buffering = false) }
        }

        override fun paused(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(isPlaying = false) }
            save()
        }

        override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
            _state.update { it.copy(buffering = newCache < 100f) }
        }

        override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
            _state.update { it.copy(durationMs = newLength) }
        }

        override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
            _state.update {
                val dur = if (it.durationMs > 0) it.durationMs else mediaPlayer.status().length()
                val secs = upNextSeconds(newTime, dur, nextEpisode != null, upNextDismissed)
                it.copy(
                    positionMs = newTime,
                    durationMs = dur,
                    upNext = secs?.let { s -> UpNext(nextTitle ?: nextEpisode?.title.orEmpty(), s) },
                )
            }
        }

        override fun finished(mediaPlayer: MediaPlayer) {
            ended = true
            _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
            save()
            if (nextEpisode != null && !upNextDismissed) playNext()
        }

        override fun error(mediaPlayer: MediaPlayer) {
            _state.update { it.copy(phase = Phase.Error, isPlaying = false, buffering = false, error = "VLC could not play this file.") }
        }
    }

    private val formatCallback = object : BufferFormatCallback {
        override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat = RV32BufferFormat(sourceWidth, sourceHeight)
        override fun allocatedBuffers(buffers: Array<ByteBuffer>) {}
    }

    private val renderCallback = RenderCallback { _, nativeBuffers, format ->
        val rowBytes = format.pitches[0]
        val size = rowBytes * format.height
        if (frameBytes.size != size) frameBytes = ByteArray(size)
        val buf = nativeBuffers[0]
        buf.rewind()
        buf.get(frameBytes, 0, size)
        val image = Image.makeRaster(ImageInfo(format.width, format.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), frameBytes, rowBytes)
        frame = image.toComposeImageBitmap()
        synchronized(recent) {
            recent.addLast(image)
            while (recent.size > 4) recent.removeFirst().close()
        }
    }

    init {
        val factory = Vlc.factory
        if (factory == null) {
            _state.update { it.copy(phase = Phase.NoVlc, buffering = false) }
        } else {
            val mp = factory.mediaPlayers().newEmbeddedMediaPlayer()
            mp.videoSurface().set(factory.videoSurfaces().newVideoSurface(formatCallback, renderCallback, true))
            mp.events().addMediaPlayerEventListener(listener)
            player = mp
            runCatching { Runtime.getRuntime().addShutdownHook(shutdownHook) }
            scope.launch { // save every 10s while playing
                while (isActive) {
                    delay(10_000L)
                    if (_state.value.isPlaying) save()
                }
            }
        }
    }

    fun open(fileId: String, fallbackTitle: String) {
        loadJob?.cancel()
        trackJob?.cancel()
        loadJob = scope.launch {
            val mp = player ?: return@launch
            val prefs = deps.prefs
            _state.update {
                it.copy(
                    phase = Phase.Loading, buffering = true, error = null, upNext = null, resumeChipMs = null,
                    positionMs = 0, durationMs = 0, audioTracks = emptyList(), subtitleTracks = emptyList(),
                )
            }
            val ctx = runCatching { deps.loadContext(fileId, fallbackTitle) }.getOrNull()
            this@DesktopPlayerViewModel.fileId = fileId
            itemId = ctx?.mediaItemId ?: "movie:$fileId"
            nextEpisode = ctx?.nextEpisode
            nextTitle = ctx?.nextEpisodeDisplayTitle
            upNextDismissed = false
            ended = false
            val url = deps.streamUrl(fileId)
            currentUrl = url
            val failure = preflight(url)
            if (failure != null) {
                _state.update { it.copy(phase = Phase.Error, error = failure, buffering = false, streamUrl = url) }
                return@launch
            }
            val resume = resumeStartMs(ctx?.resumePositionMs ?: 0L)
            val speed = prefs.speed
            _state.update {
                it.copy(
                    phase = Phase.Ready, streamUrl = url, speed = speed, volume = prefs.volume,
                    title = ctx?.displayTitle ?: fallbackTitle,
                    resumeChipMs = resume.takeIf { r -> r > 0 },
                )
            }
            mp.audio().setVolume(prefs.volume)
            mp.media().play(url, *(if (resume > 0) arrayOf(":start-time=${resume / 1000}") else emptyArray()))
            mp.controls().setRate(speed)
            ctx?.sidecarSubtitles.orEmpty().forEach { sub ->
                val name = URLEncoder.encode(sub.fileName, "UTF-8").replace("+", "%20")
                mp.media().addSlave(MediaSlaveType.SUBTITLE, "${deps.streamUrl(sub.driveFileId)}/$name", false)
            }
            launchTrackSetup(mp)
            if (resume > 0) {
                delay(3_000L)
                _state.update { it.copy(resumeChipMs = null) }
            }
        }
    }

    /** Tracks appear a moment after playback starts: apply the remembered subtitle choice once, then refresh lists. */
    private fun launchTrackSetup(mp: EmbeddedMediaPlayer) {
        trackJob?.cancel()
        trackJob = scope.launch {
            withTimeoutOrNull(8_000L) {
                while (mp.audio().trackDescriptions().isEmpty()) delay(300L)
            }
            delay(1_000L) // let embedded subtitle tracks and slaves register
            val subs = mp.subpictures().trackDescriptions().filter { it.id() >= 0 }
            val prefs = deps.prefs
            if (subs.isNotEmpty() && prefs.subsOn) {
                val lang = prefs.subsLang
                val pick = subs.firstOrNull { lang != null && it.description().contains(lang, ignoreCase = true) } ?: subs.first()
                mp.subpictures().setTrack(pick.id())
            } else {
                mp.subpictures().setTrack(-1)
            }
            refreshTracks()
        }
    }

    private fun refreshTracks() {
        val mp = player ?: return
        val aSel = mp.audio().track()
        val sSel = mp.subpictures().track()
        _state.update {
            it.copy(
                audioTracks = mp.audio().trackDescriptions().filter { t -> t.id() >= 0 }.map { t -> TrackItem(t.id(), t.description(), t.id() == aSel) },
                subtitleTracks = mp.subpictures().trackDescriptions().filter { t -> t.id() >= 0 }.map { t -> TrackItem(t.id(), t.description(), t.id() == sSel) },
            )
        }
    }

    private suspend fun preflight(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("Range", "bytes=0-0")
                when (val code = c.responseCode) {
                    401, 403 -> "Google Drive refused access ($code). Try signing in again."
                    404 -> "This file was not found in Google Drive."
                    in 400..599 -> "Google Drive returned an error ($code)."
                    else -> null
                }
            } finally {
                c.disconnect()
            }
        }.getOrElse { "Could not reach the server. Check your connection." }
    }

    fun retry() {
        if (fileId.isNotBlank()) open(fileId, _state.value.title)
    }

    // region controls
    fun togglePlay() {
        val mp = player ?: return
        if (ended) {
            restart(0L)
            return
        }
        mp.controls().setPause(mp.status().isPlaying)
    }

    private fun restart(atMs: Long) {
        val mp = player ?: return
        ended = false
        scope.launch {
            mp.media().play(currentUrl, *(if (atMs > 0) arrayOf(":start-time=${atMs / 1000}") else emptyArray()))
            mp.controls().setRate(_state.value.speed)
        }
    }

    fun seekBy(deltaMs: Long) {
        val s = _state.value
        seekTo((s.positionMs + deltaMs).coerceIn(0L, s.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE))
    }

    fun seekTo(ms: Long) {
        val mp = player ?: return
        val target = ms.coerceAtLeast(0L)
        if (ended) {
            restart(target)
            return
        }
        mp.controls().setTime(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun startOver() {
        seekTo(0L)
        _state.update { it.copy(resumeChipMs = null) }
    }

    fun setSpeed(speed: Float) {
        player?.controls()?.setRate(speed)
        deps.prefs.speed = speed
        _state.update { it.copy(speed = speed) }
    }

    fun setVolume(v: Int) {
        val vol = v.coerceIn(0, 100)
        player?.audio()?.setVolume(vol)
        if (_state.value.muted) player?.audio()?.isMute = false
        deps.prefs.volume = vol
        _state.update { it.copy(volume = vol, muted = false) }
    }

    fun toggleMute() {
        val mp = player ?: return
        val m = !_state.value.muted
        mp.audio().isMute = m
        _state.update { it.copy(muted = m) }
    }

    fun selectAudio(id: Int) {
        player?.audio()?.setTrack(id)
        refreshTracks()
    }

    /** [id] null turns subtitles off; the choice is remembered like on the phone. */
    fun selectSubtitle(id: Int?) {
        val mp = player ?: return
        mp.subpictures().setTrack(id ?: -1)
        deps.prefs.subsOn = id != null
        if (id != null) {
            val label = _state.value.subtitleTracks.firstOrNull { it.id == id }?.label.orEmpty()
            deps.prefs.subsLang = Regex("\\[(.+?)]").find(label)?.groupValues?.get(1)
        }
        refreshTracks()
    }

    fun cycleSubtitles() {
        val s = _state.value
        selectSubtitle(nextSubtitleId(s.subtitleTracks.map { it.id }, s.subtitleTracks.firstOrNull { it.selected }?.id))
    }

    val hasNext get() = nextEpisode != null

    fun playNext() {
        val next = nextEpisode ?: return
        save()
        _state.update { it.copy(episodeLabel = "S%02dE%02d".format(Locale.US, next.seasonNumber, next.episodeNumber)) }
        open(next.driveFileId, nextTitle ?: next.title)
    }

    fun dismissUpNext() {
        upNextDismissed = true
        _state.update { it.copy(upNext = null) }
    }
    // endregion

    fun save() {
        val s = _state.value
        if (fileId.isBlank() || (s.durationMs <= 0 && s.positionMs <= 0)) return
        val id = fileId
        val item = itemId
        scope.launch { runCatching { deps.saveProgress(id, item, s.positionMs, s.durationMs) } }
    }

    private fun saveBlocking() {
        val s = _state.value
        if (fileId.isBlank() || s.positionMs <= 0) return
        runCatching { runBlocking { withTimeoutOrNull(2_000L) { deps.saveProgress(fileId, itemId, s.positionMs, s.durationMs) } } }
    }

    fun close() {
        runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
        saveBlocking()
        loadJob?.cancel()
        trackJob?.cancel()
        scope.cancel()
        val mp = player ?: return
        player = null
        frame = null
        // vlcj must not be released from its own event thread or the UI thread.
        Thread {
            runCatching {
                mp.events().removeMediaPlayerEventListener(listener)
                mp.controls().stop()
                mp.release()
            }
            synchronized(recent) {
                recent.forEach { runCatching { it.close() } }
                recent.clear()
            }
        }.apply { isDaemon = true }.start()
    }
}
