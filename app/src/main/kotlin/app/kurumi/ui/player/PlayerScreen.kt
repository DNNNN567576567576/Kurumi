package app.kurumi.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import app.kurumi.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import app.kurumi.player.PlayerUiState
import app.kurumi.player.PlayerViewModel
import app.kurumi.player.TrackOption
import app.kurumi.ui.theme.KurumiRed
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    fileId: String,
    title: String,
    onBack: () -> Unit,
    vm: PlayerViewModel = koinViewModel(key = fileId) { parametersOf(fileId, title) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureHudIsVolume by remember { mutableStateOf(true) }

    // Auto-hide controls after 3.5s while playing
    LaunchedEffect(controlsVisible, state.isPlaying, interactionTick) {
        if (controlsVisible && state.isPlaying && !showTrackDialog && !showSpeedDialog) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Clear gesture HUD after 900ms
    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(900L)
            gestureHudText = null
        }
    }

    BackHandler {
        vm.persistCurrentProgress(force = true)
        onBack()
    }
    ImmersiveMode()
    PauseWhenStopped(vm)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    },
                    onDoubleTap = { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        when {
                            offset.x < width * 0.35f -> {
                                vm.seekRelative(-10_000L)
                                gestureHudIsVolume = false
                                gestureHudText = "⏪ -10s"
                            }
                            offset.x > width * 0.65f -> {
                                vm.seekRelative(10_000L)
                                gestureHudIsVolume = true
                                gestureHudText = "⏩ +10s"
                            }
                            else -> {
                                vm.togglePlayPause()
                            }
                        }
                        interactionTick++
                    },
                )
            }
            .pointerInput(Unit) {
                var startX = 0f
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        startX = offset.x
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        val deltaFraction = -dragAmount / (height * 0.7f)
                        if (startX < width * 0.5f) {
                            // Brightness adjustment on left half
                            val activity = context as? Activity ?: return@detectVerticalDragGestures
                            val lp = activity.window.attributes
                            val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                            val next = (current + deltaFraction).coerceIn(0.05f, 1.0f)
                            lp.screenBrightness = next
                            activity.window.attributes = lp
                            gestureHudIsVolume = false
                            gestureHudText = "Brightness ${(next * 100).toInt()}%"
                        } else {
                            // Volume adjustment on right half
                            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                ?: return@detectVerticalDragGestures
                            val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                            val step = (deltaFraction * maxVol * 1.4f).toInt()
                            if (step != 0) {
                                val nextVol = (curVol + step).coerceIn(0, maxVol)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                gestureHudIsVolume = true
                                gestureHudText = "Volume ${(nextVol * 100) / maxVol}%"
                            }
                        }
                    },
                )
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    player = vm.player
                    useController = false // We draw our custom Netflix-style overlay
                    keepScreenOn = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
            update = { view ->
                if (view.player !== vm.player) {
                    view.player = vm.player
                }
            },
            onRelease = { it.player = null },
        )

        // Buffering spinner
        if (state.buffering && state.error == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = KurumiRed,
                strokeWidth = 3.dp,
            )
        }

        // Gesture feedback pill
        gestureHudText?.let { text ->
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        if (gestureHudIsVolume) Icons.Filled.VolumeUp else Icons.Filled.Brightness6,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        // Custom Netflix-style Player Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && state.error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            PlayerControlsOverlay(
                state = state,
                onBack = {
                    vm.persistCurrentProgress(force = true)
                    onBack()
                },
                onTogglePlayPause = {
                    vm.togglePlayPause()
                    interactionTick++
                },
                onSeekBack = {
                    vm.seekRelative(-10_000L)
                    interactionTick++
                },
                onSeekForward = {
                    vm.seekRelative(10_000L)
                    interactionTick++
                },
                onSeekTo = { pos ->
                    vm.seekTo(pos)
                    interactionTick++
                },
                onOpenTracks = { showTrackDialog = true },
                onOpenSpeed = { showSpeedDialog = true },
                onEnterPip = { enterPipMode(context) },
                onNextEpisode = vm::playNextEpisodeNow,
            )
        }

        // Next Episode Auto-Play Countdown Card
        state.nextEpisodeCountdownSec?.let { seconds ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xE6181818),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Next episode in ${seconds}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFBDBDBD),
                    )
                    Text(
                        text = state.nextEpisodeDisplayTitle.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = vm::playNextEpisodeNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_play),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Play Now", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        TextButton(onClick = vm::cancelNextEpisodeCountdown) {
                            Text("Cancel", color = Color.White)
                        }
                    }
                }
            }
        }

        // Error overlay
        state.error?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
                    .widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Can't play \"${state.title}\"",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(message, color = Color(0xFFBDBDBD), textAlign = TextAlign.Center)
                Button(onClick = vm::retry) { Text("Retry") }
                OutlinedButton(onClick = onBack) { Text("Back") }
            }
        }
    }

    if (showTrackDialog) {
        TrackSelectionDialog(
            state = state,
            onSelectAudio = { vm.selectAudioTrack(it) },
            onSelectSubtitle = { vm.selectSubtitleTrack(it) },
            onDismiss = { showTrackDialog = false },
        )
    }

    if (showSpeedDialog) {
        SpeedSelectionDialog(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = {
                vm.setPlaybackSpeed(it)
                showSpeedDialog = false
            },
            onDismiss = { showSpeedDialog = false },
        )
    }
}

@Composable
private fun PlayerControlsOverlay(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenTracks: () -> Unit,
    onOpenSpeed: () -> Unit,
    onEnterPip: () -> Unit,
    onNextEpisode: () -> Unit,
) {
    var sliderDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E0918).copy(alpha = 0.88f),
                        Color.Transparent,
                        Color(0xFF0E0918).copy(alpha = 0.92f),
                    ),
                ),
            ),
    ) {
        // Top bar: Back, Title, Tracks, Speed, PiP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_back),
                    contentDescription = "Back",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
            IconButton(onClick = onOpenTracks) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_subtitles),
                    contentDescription = "Audio & Subtitles",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onOpenSpeed) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_speed),
                    contentDescription = "Playback speed",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onEnterPip) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_pip),
                    contentDescription = "Picture in Picture",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Center Transport: -10s, Play/Pause, +10s
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSeekBack,
                modifier = Modifier
                    .size(56.dp)
                    .background(Color(0xFF271940).copy(alpha = 0.75f), CircleShape),
            ) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_rewind10),
                    contentDescription = "Rewind 10 seconds",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(32.dp),
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(72.dp)
                    .background(KurumiRed, CircleShape),
            ) {
                Image(
                    bitmap = ImageBitmap.imageResource(if (state.isPlaying) R.drawable.pixel_pause else R.drawable.pixel_play),
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(36.dp),
                )
            }

            IconButton(
                onClick = onSeekForward,
                modifier = Modifier
                    .size(56.dp)
                    .background(Color(0xFF271940).copy(alpha = 0.75f), CircleShape),
            ) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_forward10),
                    contentDescription = "Forward 10 seconds",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        // Bottom Seekbar + Timestamps + Next Episode button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            val duration = state.durationMs.coerceAtLeast(1L).toFloat()
            val currentPos = if (sliderDragging) {
                dragPositionMs
            } else {
                state.positionMs.coerceIn(0L, state.durationMs.coerceAtLeast(1L)).toFloat()
            }

            Slider(
                value = currentPos,
                onValueChange = {
                    sliderDragging = true
                    dragPositionMs = it
                },
                onValueChangeFinished = {
                    sliderDragging = false
                    onSeekTo(dragPositionMs.toLong())
                },
                valueRange = 0f..duration,
                colors = SliderDefaults.colors(
                    thumbColor = KurumiRed,
                    activeTrackColor = KurumiRed,
                    inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${formatDuration(currentPos.toLong())} / ${formatDuration(state.durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = Color.White,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.playbackSpeed != 1.0f) {
                        Text(
                            text = "${state.playbackSpeed}x",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = KurumiRed,
                            modifier = Modifier.clickable(onClick = onOpenSpeed),
                        )
                    }
                    if (state.nextEpisode != null) {
                        TextButton(onClick = onNextEpisode) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_next),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Next Episode", color = Color.White, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSelectionDialog(
    state: PlayerUiState,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio & Subtitles", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Text(
                        "Audio Tracks",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (state.audioTracks.isEmpty()) {
                    item {
                        Text("Default Audio", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    items(state.audioTracks) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectAudio(track)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(track.label, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                            if (track.selected) {
                                Text("✓", color = KurumiRed, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Subtitles (Embedded & Sidecar)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectSubtitle(null)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Off", style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                        if (state.subtitlesDisabled || state.subtitleTracks.none { it.selected }) {
                            Text("✓", color = KurumiRed, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                items(state.subtitleTracks) { sub ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectSubtitle(sub)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(sub.label, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                        if (sub.selected && !state.subtitlesDisabled) {
                            Text("✓", color = KurumiRed, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun SpeedSelectionDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playback Speed", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                speeds.forEach { speed ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSpeed(speed) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                        )
                        if (currentSpeed == speed) {
                            Text("✓", color = KurumiRed, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun enterPipMode(context: Context) {
    val activity = context as? Activity ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { activity.enterPictureInPictureMode(params) }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Composable
private fun ImmersiveMode() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun PauseWhenStopped(vm: PlayerViewModel) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val inPip = (context as? Activity)?.isInPictureInPictureMode == true
                if (!inPip) {
                    vm.player.pause()
                    vm.persistCurrentProgress(force = true)
                }
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
