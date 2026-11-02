package app.kurumi.ui.player

import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiGradient
import app.kurumi.ui.theme.KurumiPanel
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlin.math.roundToInt

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.unit.dp

import app.kurumi.ui.PixelIcon

import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
            val hudIcon = when {
                text.startsWith("⏪") -> R.drawable.px_undo
                text.startsWith("⏩") -> R.drawable.px_redo
                text.startsWith("Volume") -> R.drawable.px_headphone
                else -> R.drawable.px_sun
            }
            val hudLabel = text.removePrefix("⏪").removePrefix("⏩").trim()
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .clip(RoundedCornerShape(50))
                    .background(KurumiPanel)
                    .border(1.dp, KurumiEdge, RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PixelIcon(
                    painter = painterResource(hudIcon),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = hudLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = KurumiText,
                )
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
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(KurumiPanel)
                    .border(1.dp, KurumiEdge, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Next episode in ${seconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = KurumiTextDim,
                )
                Text(
                    text = state.nextEpisodeDisplayTitle.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = KurumiText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GradientButton(text = "Play Now", onClick = vm::playNextEpisodeNow)
                    TextButton(onClick = vm::cancelNextEpisodeCountdown) {
                        Text("Cancel", color = KurumiTextDim)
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
                    color = KurumiText,
                    textAlign = TextAlign.Center,
                )
                Text(message, color = KurumiTextDim, textAlign = TextAlign.Center)
                GradientButton(text = "Retry", onClick = vm::retry)
                TextButton(onClick = onBack) { Text("Back", color = KurumiTextDim) }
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
            GlassCircle(size = 44.dp, onClick = onBack) {
                PixelIcon(painter = painterResource(R.drawable.px_arrow_left),
                    contentDescription = "Back",
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = KurumiText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCircle(size = 44.dp, onClick = onOpenTracks) {
                    PixelIcon(painter = painterResource(R.drawable.px_badge_captions),
                        contentDescription = "Audio & Subtitles",
                        modifier = Modifier.size(24.dp),
                    )
                }
                GlassCircle(size = 44.dp, onClick = onOpenSpeed) {
                    PixelIcon(painter = painterResource(R.drawable.px_speed_fast),
                        contentDescription = "Playback speed",
                        modifier = Modifier.size(24.dp),
                    )
                }
                GlassCircle(size = 44.dp, onClick = onEnterPip) {
                    PixelIcon(painter = painterResource(R.drawable.px_picture_in_picture),
                        contentDescription = "Picture in Picture",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // Center Transport: -10s, Play/Pause, +10s
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassCircle(size = 58.dp, onClick = onSeekBack) {
                PixelIcon(painter = painterResource(R.drawable.px_undo),
                    contentDescription = "Rewind 10 seconds",
                    modifier = Modifier.size(34.dp),
                )
            }

            GlassCircle(size = 80.dp, onClick = onTogglePlayPause, accent = true) {
                if (state.buffering && state.error == null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        color = Color(0xFFE040FB),
                        trackColor = Color(0x33CBB6E2),
                        strokeWidth = 3.dp,
                    )
                } else {
                    PixelIcon(painter = painterResource(if (state.isPlaying) R.drawable.px_pause else R.drawable.px_play),
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(40.dp),
                    )
                }
            }

            GlassCircle(size = 58.dp, onClick = onSeekForward) {
                PixelIcon(painter = painterResource(R.drawable.px_redo),
                    contentDescription = "Forward 10 seconds",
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

            PremiumSeekBar(
                value = currentPos,
                duration = duration,
                bufferedFraction = (state.bufferedPositionMs.toFloat() / duration).coerceIn(0f, 1f),
                dragging = sliderDragging,
                onValueChange = {
                    sliderDragging = true
                    dragPositionMs = it
                },
                onValueChangeFinished = {
                    sliderDragging = false
                    onSeekTo(dragPositionMs.toLong())
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val left = (state.durationMs - currentPos.toLong()).coerceAtLeast(0L)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatDuration(currentPos.toLong()),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = KurumiText,
                    )
                    Text(
                        text = " / ${formatDuration(state.durationMs)}  ·  ${formatDuration(left)} left",
                        style = MaterialTheme.typography.labelMedium,
                        color = KurumiTextDim,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.playbackSpeed != 1.0f) {
                        GlassPill(onClick = onOpenSpeed) {
                            Text(
                                text = "${state.playbackSpeed}x",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = KurumiRed,
                            )
                        }
                    }
                    if (state.nextEpisode != null) {
                        GlassPill(onClick = onNextEpisode) {
                            PixelIcon(painter = painterResource(R.drawable.px_forward),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Next Episode", color = KurumiText, fontWeight = FontWeight.SemiBold)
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
    PlayerDialog(title = "Audio & Subtitles", confirmText = "Close", onDismiss = onDismiss) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { DialogSection("Audio") }
            if (state.audioTracks.isEmpty()) {
                item { OptionRow("Default Audio", selected = true, onClick = {}) }
            } else {
                items(state.audioTracks) { track ->
                    OptionRow(track.label, selected = track.selected) {
                        onSelectAudio(track)
                        onDismiss()
                    }
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                DialogSection("Subtitles")
            }
            item {
                OptionRow(
                    "Off",
                    selected = state.subtitlesDisabled || state.subtitleTracks.none { it.selected },
                ) {
                    onSelectSubtitle(null)
                    onDismiss()
                }
            }
            items(state.subtitleTracks) { sub ->
                OptionRow(sub.label, selected = sub.selected && !state.subtitlesDisabled) {
                    onSelectSubtitle(sub)
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun SpeedSelectionDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    PlayerDialog(title = "Playback Speed", confirmText = "Cancel", onDismiss = onDismiss) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(speeds) { speed ->
                OptionRow(
                    label = if (speed == 1.0f) "1.0x  Normal" else "${speed}x",
                    selected = currentSpeed == speed,
                ) { onSelectSpeed(speed) }
            }
        }
    }
}

@Composable
private fun PlayerDialog(
    title: String,
    confirmText: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, KurumiEdge, shape),
        shape = shape,
        containerColor = Color(0xFF140D22),
        titleContentColor = KurumiText,
        textContentColor = KurumiText,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = content,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(confirmText, color = KurumiRed, fontWeight = FontWeight.SemiBold) }
        },
    )
}

@Composable
private fun DialogSection(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = KurumiRed,
        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0x33A62DE8) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) KurumiText else KurumiTextDim,
        )
        if (selected) {
            PixelIcon(
                painter = painterResource(R.drawable.px_check),
                contentDescription = "Selected",
                modifier = Modifier.size(20.dp),
            )
        }
    }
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
        val activity = context as? Activity
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        // Video fills the screen in landscape; restore normal rotation when leaving the player.
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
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

private val SeekTrackBg = Color(0xFF1A112B)
private val SeekTrackEdge = Color(0xFF3B2563)

/** Slim dark-violet seek bar: buffered strip, gradient progress, glowing round thumb. */
@Composable
private fun PremiumSeekBar(
    value: Float,
    duration: Float,
    bufferedFraction: Float,
    dragging: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = (value / duration).coerceIn(0f, 1f)
    val trackShape = RoundedCornerShape(50)
    var widthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current
    val thumbSize = if (dragging) 20.dp else 14.dp
    val thumbPx = with(density) { thumbSize.toPx() }
    fun valueAt(x: Float) = (x / widthPx).coerceIn(0f, 1f) * duration

    Box(
        modifier = modifier
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(duration) {
                detectTapGestures(onTap = {
                    onValueChange(valueAt(it.x))
                    onValueChangeFinished()
                })
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { onValueChange(valueAt(it.x)) },
                    onDragEnd = onValueChangeFinished,
                    onDragCancel = onValueChangeFinished,
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onValueChange(valueAt(change.position.x))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (dragging) 8.dp else 5.dp)
                .clip(trackShape)
                .background(SeekTrackBg)
                .border(1.dp, SeekTrackEdge, trackShape),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(bufferedFraction)
                    .background(Color(0x40CBB6E2)),
            )
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(Brush.horizontalGradient(KurumiGradient)),
            )
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((progress * (widthPx - thumbPx)).roundToInt(), 0) }
                .size(thumbSize)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0x66E040FB), Color.Transparent),
                            radius = size.minDimension * 1.3f,
                        ),
                        radius = size.minDimension * 1.3f,
                    )
                }
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFF3E5FF), Color(0xFFC77DFF))))
                .border(2.dp, Color(0xFFE040FB), CircleShape),
        )
    }
}

