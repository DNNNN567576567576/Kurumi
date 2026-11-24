package app.kurumi.player

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.SubtitleTrackRef
import app.kurumi.core.repository.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Locale

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val selected: Boolean,
)

data class PlayerUiState(
    val driveFileId: String,
    val title: String,
    val mediaItemId: String = "",
    val error: String? = null,
    val buffering: Boolean = true,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val nextEpisode: EpisodeItem? = null,
    val nextEpisodeDisplayTitle: String? = null,
    val nextEpisodeCountdownSec: Int? = null,
)

/**
 * Owns the ExoPlayer instance so it survives rotation and is released exactly once
 * in [onCleared]. Handles sidecar `.srt/.ass/.ssa/.vtt` subtitles, track selection,
 * playback speed, periodic watch progress persistence, and next-episode auto-play.
 */
@OptIn(UnstableApi::class)
class PlayerViewModel(
    app: Application,
    dataSourceFactory: DriveDataSourceFactory,
    private val repository: LibraryRepository,
    initialFileId: String,
    initialTitle: String,
) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(PlayerUiState(driveFileId = initialFileId, title = initialTitle))
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var countdownJob: Job? = null
    private var lastPersistedAtMs: Long = 0L

    val player: ExoPlayer = ExoPlayer.Builder(app)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()
        .apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    // IDLE is the gap before prepare() finishes, so it counts as loading too.
                    val isBuffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                    _state.update {
                        it.copy(
                            buffering = isBuffering,
                            durationMs = duration.coerceAtLeast(0L),
                            positionMs = currentPosition.coerceAtLeast(0L),
                            bufferedPositionMs = bufferedPosition.coerceAtLeast(0L),
                        )
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        persistCurrentProgress(force = true)
                        maybeStartNextEpisodeCountdown()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _state.update {
                        it.copy(
                            isPlaying = isPlaying,
                            positionMs = currentPosition.coerceAtLeast(0L),
                            durationMs = duration.coerceAtLeast(0L),
                        )
                    }
                    if (!isPlaying) {
                        persistCurrentProgress(force = true)
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    refreshTrackOptions(tracks)
                }

                override fun onPlayerError(error: PlaybackException) {
                    _state.update {
                        it.copy(error = DriveDataSource.userMessage(error), buffering = false)
                    }
                }
            })
        }

    init {
        loadMedia(initialFileId, initialTitle)
        startPositionTicker()
    }

    fun loadMedia(fileId: String, fallbackTitle: String) {
        countdownJob?.cancel()
        viewModelScope.launch {
            val ctx = repository.getPlaybackContext(fileId, fallbackTitle)
            _state.update {
                it.copy(
                    driveFileId = ctx.driveFileId,
                    title = ctx.displayTitle,
                    mediaItemId = ctx.mediaItemId,
                    error = null,
                    buffering = true,
                    positionMs = ctx.resumePositionMs,
                    durationMs = 0L,
                    nextEpisode = ctx.nextEpisode,
                    nextEpisodeDisplayTitle = ctx.nextEpisodeDisplayTitle,
                    nextEpisodeCountdownSec = null,
                )
            }

            val subtitleConfigs = ctx.sidecarSubtitles.mapIndexed { idx, sub ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(DriveApi.mediaUrl(sub.driveFileId)))
                    .setMimeType(subtitleMimeType(sub.fileName))
                    .setLanguage(sub.language ?: "und")
                    .setLabel(sub.language?.uppercase(Locale.US) ?: sub.fileName)
                    .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            }

            val mediaItem = MediaItem.Builder()
                .setMediaId(ctx.driveFileId)
                .setUri(DriveApi.mediaUrl(ctx.driveFileId))
                .setSubtitleConfigurations(subtitleConfigs)
                .build()

            player.setMediaItem(mediaItem, ctx.resumePositionMs)
            player.playWhenReady = true
            player.prepare()
        }
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
        persistCurrentProgress(force = true)
    }

    fun seekRelative(deltaMs: Long) {
        val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        player.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun selectAudioTrack(option: TrackOption) {
        val groups = player.currentTracks.groups
        val group = groups.getOrNull(option.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .build()
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        if (option == null) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            _state.update { it.copy(subtitlesDisabled = true) }
        } else {
            val groups = player.currentTracks.groups
            val group = groups.getOrNull(option.groupIndex) ?: return
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
            _state.update { it.copy(subtitlesDisabled = false) }
        }
    }

    fun playNextEpisodeNow() {
        countdownJob?.cancel()
        val next = _state.value.nextEpisode ?: return
        val nextTitle = _state.value.nextEpisodeDisplayTitle ?: next.title
        persistCurrentProgress(force = true)
        loadMedia(next.driveFileId, nextTitle)
    }

    fun cancelNextEpisodeCountdown() {
        countdownJob?.cancel()
        _state.update { it.copy(nextEpisodeCountdownSec = null) }
    }

    fun retry() {
        _state.update { it.copy(error = null, buffering = true) }
        player.prepare()
        player.play()
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                if (player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf,
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastPersistedAtMs >= 10_000L) {
                        persistCurrentProgress(force = false)
                    }
                }
                delay(500L)
            }
        }
    }

    private fun maybeStartNextEpisodeCountdown() {
        if (_state.value.nextEpisode == null) return
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (remaining in 8 downTo 1) {
                _state.update { it.copy(nextEpisodeCountdownSec = remaining) }
                delay(1_000L)
            }
            _state.update { it.copy(nextEpisodeCountdownSec = null) }
            playNextEpisodeNow()
        }
    }

    private fun refreshTrackOptions(tracks: Tracks) {
        val audioList = mutableListOf<TrackOption>()
        val subList = mutableListOf<TrackOption>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val lang = format.language?.let { Locale(it).displayLanguage.ifBlank { it } }
                        val label = buildString {
                            append(format.label ?: lang ?: "Audio ${audioList.size + 1}")
                            if (format.channelCount > 0) append(" (${format.channelCount}ch)")
                        }
                        audioList += TrackOption(
                            groupIndex = groupIdx,
                            trackIndex = i,
                            label = label,
                            language = format.language,
                            selected = group.isTrackSelected(i),
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val lang = format.language?.let { Locale(it).displayLanguage.ifBlank { it } }
                        val label = format.label ?: lang ?: "Subtitle ${subList.size + 1}"
                        subList += TrackOption(
                            groupIndex = groupIdx,
                            trackIndex = i,
                            label = label,
                            language = format.language,
                            selected = group.isTrackSelected(i),
                        )
                    }
                }
            }
        }

        val disabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        _state.update {
            it.copy(
                audioTracks = audioList,
                subtitleTracks = subList,
                subtitlesDisabled = disabled,
            )
        }
    }

    fun persistCurrentProgress(force: Boolean) {
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val s = _state.value
        val itemId = s.mediaItemId.ifBlank { "movie:${s.driveFileId}" }
        if (dur <= 0L && !force) return
        lastPersistedAtMs = System.currentTimeMillis()
        viewModelScope.launch {
            repository.saveWatchProgress(
                driveFileId = s.driveFileId,
                mediaItemId = itemId,
                positionMs = pos,
                durationMs = dur,
            )
        }
    }

    override fun onCleared() {
        tickerJob?.cancel()
        countdownJob?.cancel()
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val s = _state.value
        val itemId = s.mediaItemId.ifBlank { "movie:${s.driveFileId}" }
        if (dur > 0L && pos > 0L) {
            runBlocking {
                runCatching {
                    repository.saveWatchProgress(
                        driveFileId = s.driveFileId,
                        mediaItemId = itemId,
                        positionMs = pos,
                        durationMs = dur,
                    )
                }
            }
        }
        player.release()
    }

    private fun subtitleMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "vtt" -> androidx.media3.common.MimeTypes.TEXT_VTT
            "ass", "ssa" -> androidx.media3.common.MimeTypes.TEXT_SSA
            else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
        }
    }
}
