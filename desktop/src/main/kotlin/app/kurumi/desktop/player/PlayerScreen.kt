package app.kurumi.desktop.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.window.WindowPlacement
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_arrow_left
import app.kurumi.ui.res.px_badge_captions
import app.kurumi.ui.res.px_check
import app.kurumi.ui.res.px_forward
import app.kurumi.ui.res.px_headphone
import app.kurumi.ui.res.px_pause
import app.kurumi.ui.res.px_picture_in_picture
import app.kurumi.ui.res.px_play
import app.kurumi.ui.res.px_redo
import app.kurumi.ui.res.px_speed_fast
import app.kurumi.ui.res.px_undo
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.KeyLabel
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiError
import app.kurumi.ui.theme.KurumiMono
import app.kurumi.ui.theme.KurumiPanel
import app.kurumi.ui.theme.KurumiPink
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.VcrKey
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import java.awt.Cursor
import java.awt.Desktop
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import java.net.URI
import java.nio.file.Files

private enum class Menu { Speed, Subtitles, Audio }

private val BlankCursor = PointerIcon(
    Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "blank"),
)

@Composable
fun PlayerScreen(request: PlayRequest, onBack: () -> Unit) {
    val deps = LocalPlayerDeps.current
    if (deps == null) {
        MessageScreen("Player is not configured", onBack)
        return
    }
    val vm = remember(request.fileId) { DesktopPlayerViewModel(deps, request.title, request.episodeLabel) }
    val windowState = LocalKurumiWindowState.current
    DisposableEffect(vm) {
        vm.open(request.fileId, request.title)
        onDispose {
            vm.close()
            if (windowState?.placement == WindowPlacement.Fullscreen) windowState.placement = WindowPlacement.Floating
        }
    }
    val state by vm.state.collectAsState()

    when (state.phase) {
        Phase.NoVlc -> NoVlcScreen(state.streamUrl.ifBlank { deps.streamUrl(request.fileId) }, onBack)
        Phase.Error -> ErrorScreen(state.error.orEmpty(), onRetry = vm::retry, onBack = onBack)
        else -> PlayerSurface(vm, state, onBack)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerSurface(vm: DesktopPlayerViewModel, state: PlayerUiState, onBack: () -> Unit) {
    val windowState = LocalKurumiWindowState.current
    val focus = remember { FocusRequester() }
    var lastActivity by remember { mutableStateOf(System.currentTimeMillis()) }
    var controlsVisible by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    val frame = vm.frame

    fun poke() { lastActivity = System.currentTimeMillis(); controlsVisible = true }
    fun back() { vm.save(); onBack() }
    fun toggleFullscreen() {
        windowState?.let { it.placement = if (it.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen }
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(lastActivity, state.isPlaying, menu) {
        if (state.isPlaying && menu == null) {
            delay(3_000L)
            controlsVisible = false
        } else controlsVisible = true
    }

    val hideCursor = !controlsVisible && state.isPlaying
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val action = playerActionFor(e.key, e.isShiftPressed) ?: return@onPreviewKeyEvent false
                poke()
                when (action) {
                    PlayerAction.TogglePlay -> vm.togglePlay()
                    PlayerAction.SeekBack -> vm.seekBy(-10_000L)
                    PlayerAction.SeekForward -> vm.seekBy(10_000L)
                    PlayerAction.VolumeUp -> vm.setVolume(state.volume + 5)
                    PlayerAction.VolumeDown -> vm.setVolume(state.volume - 5)
                    PlayerAction.ToggleMute -> vm.toggleMute()
                    PlayerAction.ToggleFullscreen -> toggleFullscreen()
                    PlayerAction.Escape -> when {
                        menu != null -> menu = null
                        windowState?.placement == WindowPlacement.Fullscreen -> toggleFullscreen()
                        else -> back()
                    }
                    PlayerAction.NextEpisode -> vm.playNext()
                    PlayerAction.CycleSubtitles -> vm.cycleSubtitles()
                    PlayerAction.SpeedDown -> vm.setSpeed(stepSpeed(state.speed, -1))
                    PlayerAction.SpeedUp -> vm.setSpeed(stepSpeed(state.speed, 1))
                }
                true
            }
            .onPointerEvent(PointerEventType.Move) { poke() }
            .pointerHoverIcon(if (hideCursor) BlankCursor else PointerIcon.Default),
    ) {
        // Video: direct-rendered frame, letterboxed. No overlays tint it.
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (menu != null) menu = null else vm.togglePlay(); poke(); focus.requestFocus() },
                        onDoubleTap = { toggleFullscreen() },
                    )
                },
        ) {
            val img = frame ?: return@Canvas
            val scale = minOf(size.width / img.width, size.height / img.height)
            val w = (img.width * scale).toInt()
            val h = (img.height * scale).toInt()
            drawImage(
                img,
                dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
                dstSize = IntSize(w, h),
                filterQuality = FilterQuality.Medium,
            )
        }

        if (state.buffering) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(40.dp), color = KurumiPink, trackColor = KurumiEdge, strokeWidth = 3.dp)
        }

        AnimatedVisibility(controlsVisible, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            TopBar(state, onBack = ::back)
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            // Chips sit above the controls whether or not they are visible.
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                state.upNext?.let { UpNextCard(it, onPlay = vm::playNext, onCancel = vm::dismissUpNext) }
            }
            AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                BottomBar(vm, state, menu, onMenu = { menu = if (menu == it) null else it }, onFullscreen = ::toggleFullscreen, isFullscreen = windowState?.placement == WindowPlacement.Fullscreen)
            }
        }

        state.resumeChipMs?.let { ms ->
            ResumeChip(ms, onStartOver = vm::startOver, Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 84.dp))
        }
    }
}

@Composable
private fun TopBar(state: PlayerUiState, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconKey(Res.drawable.px_arrow_left, onBack)
        Column(Modifier.weight(1f)) {
            Text(state.title, color = KurumiText, fontFamily = KurumiMono, fontSize = 16.sp, maxLines = 1)
            state.episodeLabel?.let { OsdText(it, color = KurumiPink) }
        }
    }
}

@Composable
private fun IconKey(icon: DrawableResource, onClick: () -> Unit, accent: Boolean = false, size: Int = 40) {
    GlassCircle(size.dp, onClick, accent = accent) {
        Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(KurumiRed))
    }
}

@Composable
private fun BottomBar(
    vm: DesktopPlayerViewModel,
    state: PlayerUiState,
    menu: Menu?,
    onMenu: (Menu) -> Unit,
    onFullscreen: () -> Unit,
    isFullscreen: Boolean,
) {
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SeekBar(state.positionMs, state.durationMs, onSeek = vm::seekTo, Modifier.weight(1f))
                Text(
                    "${formatTime(state.positionMs)} / ${formatTime(state.durationMs)}",
                    color = KurumiText, fontFamily = KurumiMono, fontSize = 13.sp, maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VcrKey(
                    label = if (state.isPlaying) "Pause" else "Play",
                    onClick = vm::togglePlay,
                    icon = painterResource(if (state.isPlaying) Res.drawable.px_pause else Res.drawable.px_play),
                )
                IconKey(Res.drawable.px_undo, { vm.seekBy(-10_000L) })
                IconKey(Res.drawable.px_redo, { vm.seekBy(10_000L) })
                VolumeControl(state, vm)
                Spacer(Modifier.weight(1f))
                if (vm.hasNext) VcrKey("Next", vm::playNext, icon = painterResource(Res.drawable.px_forward), primary = false)
                VcrKey(speedLabel(state.speed), { onMenu(Menu.Speed) }, icon = painterResource(Res.drawable.px_speed_fast), primary = false)
                VcrKey("CC", { onMenu(Menu.Subtitles) }, icon = painterResource(Res.drawable.px_badge_captions), primary = false)
                VcrKey("Audio", { onMenu(Menu.Audio) }, icon = painterResource(Res.drawable.px_headphone), primary = false)
                IconKey(Res.drawable.px_picture_in_picture, onFullscreen, accent = isFullscreen)
            }
        }
        if (menu != null) {
            MenuPanel(
                menu, state, vm,
                Modifier.align(Alignment.TopEnd).offset(y = (-4).dp).padding(end = 24.dp).wrapAbove(),
            )
        }
    }
}

/** Anchors the panel's bottom edge to the top of the bar (panel grows upward). */
private fun Modifier.wrapAbove(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Int.MAX_VALUE))
    layout(p.width, 0) { p.place(0, -p.height) }
}

@Composable
private fun MenuPanel(menu: Menu, state: PlayerUiState, vm: DesktopPlayerViewModel, modifier: Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Column(
        modifier
            .widthIn(min = 200.dp, max = 360.dp)
            .background(KurumiPanel, shape)
            .border(1.dp, KurumiEdge, shape)
            .padding(vertical = 6.dp),
    ) {
        when (menu) {
            Menu.Speed -> SPEEDS.forEach { MenuRow(speedLabel(it), it == state.speed) { vm.setSpeed(it) } }
            Menu.Subtitles -> {
                MenuRow("Off", state.subtitlesOff) { vm.selectSubtitle(null) }
                state.subtitleTracks.forEach { t -> MenuRow(t.label, t.selected) { vm.selectSubtitle(t.id) } }
            }
            Menu.Audio -> {
                if (state.audioTracks.isEmpty()) MenuRow("No audio tracks", false) {}
                state.audioTracks.forEach { t -> MenuRow(t.label, t.selected) { vm.selectAudio(t.id) } }
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(16.dp)) {
            if (selected) Image(painterResource(Res.drawable.px_check), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(KurumiPink))
        }
        Text(label, color = if (selected) KurumiPink else KurumiText, fontFamily = KurumiMono, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun VolumeControl(state: PlayerUiState, vm: DesktopPlayerViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // No volume glyph in the pixel set, so the mute key is a labelled key.
        VcrKey(if (state.muted || state.volume == 0) "Mute" else "Vol", vm::toggleMute, primary = false)
        val set = { x: Float, w: Float -> vm.setVolume((seekFraction(x, w) * 100).toInt()) }
        Canvas(
            Modifier.padding(horizontal = 8.dp).width(100.dp).height(28.dp)
                .pointerInput(Unit) { detectTapGestures { set(it.x, size.width.toFloat()) } }
                .pointerInput(Unit) { detectDragGestures { c, _ -> set(c.position.x, size.width.toFloat()) } },
        ) {
            val f = if (state.muted) 0f else state.volume / 100f
            val h = 6.dp.toPx()
            val y = (size.height - h) / 2
            drawRect(KurumiEdge, Offset(0f, y), Size(size.width, h))
            drawRect(KurumiPink, Offset(0f, y), Size(size.width * f, h))
            drawCircle(KurumiPink, 6.dp.toPx(), Offset(size.width * f, size.height / 2))
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    var widthPx by remember { mutableStateOf(0f) }
    var hoverX by remember { mutableStateOf<Float?>(null) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val density = LocalDensity.current

    Box(
        modifier
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .onPointerEvent(PointerEventType.Move) { hoverX = it.changes.firstOrNull()?.position?.x }
            .onPointerEvent(PointerEventType.Exit) { hoverX = null }
            .pointerInput(durationMs) {
                detectTapGestures { onSeek((seekFraction(it.x, size.width.toFloat()) * durationMs).toLong()) }
            }
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { dragFraction = seekFraction(it.x, size.width.toFloat()) },
                    onDrag = { change, _ -> dragFraction = seekFraction(change.position.x, size.width.toFloat()) },
                    onDragEnd = { dragFraction?.let { onSeek((it * durationMs).toLong()) }; dragFraction = null },
                    onDragCancel = { dragFraction = null },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val h = 6.dp.toPx()
            val y = (size.height - h) / 2
            drawRect(KurumiEdge, Offset(0f, y), Size(size.width, h))
            drawRect(KurumiPink, Offset(0f, y), Size(size.width * fraction, h))
            drawCircle(KurumiPink, 7.dp.toPx(), Offset(size.width * fraction, size.height / 2))
        }
        val hx = hoverX
        if (hx != null && durationMs > 0 && widthPx > 0) {
            val label = formatTime((seekFraction(hx, widthPx) * durationMs).toLong())
            Box(
                Modifier
                    .offset { IntOffset((hx - with(density) { 32.dp.toPx() }).toInt().coerceIn(0, (widthPx - with(density) { 64.dp.toPx() }).toInt().coerceAtLeast(0)), with(density) { (-26).dp.roundToPx() }) }
                    .background(KurumiPanel, RoundedCornerShape(3.dp))
                    .border(1.dp, KurumiEdge, RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) { OsdText(label, color = KurumiText) }
        }
    }
}

@Composable
private fun ResumeChip(positionMs: Long, onStartOver: () -> Unit, modifier: Modifier) {
    Row(
        modifier.background(KurumiPanel, RoundedCornerShape(3.dp)).border(1.dp, KurumiEdge, RoundedCornerShape(3.dp)).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OsdText("Resuming from ${formatTime(positionMs)}", color = KurumiText)
        VcrKey("Start over", onStartOver, primary = false)
    }
}

@Composable
private fun UpNextCard(next: UpNext, onPlay: () -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier.widthIn(max = 380.dp).background(KurumiPanel, RoundedCornerShape(3.dp)).border(1.dp, KurumiPink, RoundedCornerShape(3.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OsdText("Up next", color = KurumiPink)
        Text(next.label, color = KurumiText, fontFamily = KurumiMono, fontSize = 13.sp, maxLines = 2)
        OsdText("playing in ${next.seconds}", color = KurumiTextDim)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VcrKey("Play now", onPlay)
            VcrKey("Cancel", onCancel, primary = false)
        }
    }
}

@Composable
private fun CenterCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(KurumiBg), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).background(KurumiPanel, RoundedCornerShape(3.dp)).border(1.dp, KurumiEdge, RoundedCornerShape(3.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
    }
}

@Composable
private fun MessageScreen(message: String, onBack: () -> Unit) = CenterCard {
    OsdText(message, color = KurumiError)
    VcrKey("Back", onBack, primary = false)
}

@Composable
private fun ErrorScreen(message: String, onRetry: () -> Unit, onBack: () -> Unit) = CenterCard {
    OsdText("Playback error", color = KurumiError)
    Text(message, color = KurumiText, fontFamily = KurumiMono, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        VcrKey("Retry", onRetry)
        VcrKey("Back", onBack, primary = false)
    }
}

@Composable
private fun NoVlcScreen(streamUrl: String, onBack: () -> Unit) = CenterCard {
    OsdText("VLC is needed to play videos on PC", color = KurumiText)
    Text("Kurumi plays videos with the free VLC player. Install it, then reopen this video.", color = KurumiTextDim, fontFamily = KurumiMono, fontSize = 12.sp)
    VcrKey("Get VLC", { runCatching { Desktop.getDesktop().browse(URI("https://www.videolan.org/vlc/")) } })
    VcrKey("Open in another player", { openInOtherPlayer(streamUrl) }, primary = false)
    VcrKey("Back", onBack, primary = false)
}

/** An .m3u file is handed to the default media player; plain browse() would open a browser instead. */
private fun openInOtherPlayer(url: String) {
    runCatching {
        val f = Files.createTempFile("kurumi-stream", ".m3u").toFile().apply { writeText(url + "\n"); deleteOnExit() }
        Desktop.getDesktop().open(f)
    }.onFailure { runCatching { Desktop.getDesktop().browse(URI(url)) } }
}
