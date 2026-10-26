package app.kurumi.player

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.kurumi.core.drive.DriveApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerUiState(
    val title: String,
    val error: String? = null,
    val buffering: Boolean = true,
)

/**
 * Owns the ExoPlayer instance so it survives rotation and is released exactly once
 * in [onCleared] (no leaks tied to Activity/Compose lifecycles).
 */
@OptIn(UnstableApi::class)
class PlayerViewModel(
    app: Application,
    dataSourceFactory: DriveDataSourceFactory,
    private val fileId: String,
    title: String,
) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(PlayerUiState(title))
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(app)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()
        .apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    _state.value = _state.value.copy(buffering = playbackState == Player.STATE_BUFFERING)
                }

                override fun onPlayerError(error: PlaybackException) {
                    _state.value = _state.value.copy(error = DriveDataSource.userMessage(error), buffering = false)
                }
            })
            setMediaItem(MediaItem.fromUri(DriveApi.mediaUrl(fileId)))
            playWhenReady = true
            prepare()
        }

    fun retry() {
        _state.value = _state.value.copy(error = null, buffering = true)
        player.prepare()
        player.play()
    }

    override fun onCleared() {
        player.release()
    }
}
