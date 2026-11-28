package app.kurumi.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.FixMatchUiState
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_search
import app.kurumi.ui.res.px_tv
import app.kurumi.ui.res.px_video
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.GradientProgress
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiError
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.SealStamp
import app.kurumi.ui.theme.ShimmerImage
import app.kurumi.ui.theme.glass
import app.kurumi.ui.theme.hardShadow
import org.jetbrains.compose.resources.painterResource
import java.util.Locale

/** Visible lavender 2dp ring while this element (or a child) holds keyboard focus. Place BEFORE clickable/focusable. */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(3.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.hasFocus }.then(if (focused) Modifier.border(2.dp, KurumiRed, shape) else Modifier)
}

/** Hand cursor on hover. */
fun Modifier.handCursor(): Modifier = pointerHoverIcon(PointerIcon.Hand)

/**
 * Desktop poster-card affordances: lifts 2dp on hover, lavender border drawn around the 2:3 poster area
 * (1dp on hover, 2dp on keyboard focus), and a hand cursor.
 */
fun Modifier.posterHover(): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    this
        .hoverable(source)
        .handCursor()
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer { translationY = if (hovered) -2.dp.toPx() else 0f }
        .drawWithContent {
            drawContent()
            if (hovered || focused) {
                val w = (if (focused) 2.dp else 1.dp).toPx()
                drawRoundRect(
                    KurumiRed,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.width * 1.5f - w),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                    style = Stroke(w),
                )
            }
        }
}

/** Runs [action] on Enter (key down). */
fun Modifier.onEnter(action: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && e.key == Key.Enter) { action(); true } else false
}

@Composable
fun kurumiFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = KurumiRed,
    unfocusedBorderColor = KurumiEdge,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedTextColor = KurumiText,
    unfocusedTextColor = KurumiText,
    focusedLabelColor = KurumiRed,
    unfocusedLabelColor = KurumiTextDim,
    cursorColor = KurumiRed,
)

@Composable
fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().hardShadow(3.dp, 3.dp).glass().padding(20.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = KurumiText)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    loading: Boolean = false,
    primaryAction: Pair<String, () -> Unit>? = null,
) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (loading) CircularProgressIndicator(color = KurumiRed, trackColor = KurumiEdge, strokeWidth = 2.dp)
            Text(title, style = MaterialTheme.typography.titleLarge, color = KurumiText, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = KurumiTextDim, textAlign = TextAlign.Center)
            primaryAction?.let { (label, onClick) ->
                Spacer(Modifier.height(6.dp))
                GradientButton(text = label, onClick = onClick)
            }
        }
    }
}

@Composable
fun ScanStatusBanner(scanState: ScanState, onRetry: () -> Unit) {
    if (scanState == ScanState.Idle) return
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).glass().padding(horizontal = 14.dp, vertical = 12.dp)) {
        when (scanState) {
            ScanState.Idle -> Unit
            is ScanState.Scanning -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Scanning ${scanState.sectionName}…", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = KurumiText)
                    Text("${scanState.foldersVisited} folders · ${scanState.videosFound} videos", style = MaterialTheme.typography.labelMedium, color = KurumiTextDim)
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(color = KurumiRed, trackColor = KurumiEdge, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
            is ScanState.EnrichingMetadata -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Matching posters: ${scanState.currentTitle}", style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, color = KurumiText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${scanState.completed}/${scanState.total}", style = MaterialTheme.typography.labelMedium, color = KurumiTextDim)
                }
                Spacer(Modifier.height(10.dp))
                GradientProgress(scanState.completed.toFloat() / scanState.total.coerceAtLeast(1).toFloat())
            }
            is ScanState.Error -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(scanState.message, style = MaterialTheme.typography.bodySmall, color = KurumiError, modifier = Modifier.weight(1f))
                TextButton(onClick = onRetry) { Text("Retry", color = KurumiRed, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
fun PosterThumbnail(posterUrl: String?, isSeries: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier.clip(shape).background(KurumiSurface).border(1.dp, KurumiEdge, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (posterUrl != null) {
            ShimmerImage(posterUrl, null, Modifier.fillMaxSize(), ContentScale.Crop)
        } else {
            PixelIcon(painterResource(if (isSeries) Res.drawable.px_tv else Res.drawable.px_video), null, Modifier.size(28.dp))
        }
    }
}

@Composable
fun SmallBadge(text: String, highlight: Boolean = false) {
    val shape = RoundedCornerShape(2.dp)
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (highlight) KurumiRed else KurumiTextDim,
        modifier = Modifier.clip(shape).background(KurumiBg).border(1.dp, KurumiEdge, shape).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaBadgesRow(resolution: String?, releaseGroup: String?, hasSubtitles: Boolean, extraText: String?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        resolution?.uppercase()?.let { SmallBadge(it) }
        releaseGroup?.let { SmallBadge(it) }
        if (hasSubtitles) GlassBadge { Text("CC", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = KurumiTextDim) }
        extraText?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiTextDim, modifier = Modifier.align(Alignment.CenterVertically)) }
    }
}

fun formatSize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return String.format(Locale.US, if (i >= 3) "%.2f %s" else "%.0f %s", v, units[i])
}

@Composable
fun FixMatchDialog(
    state: FixMatchUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectCandidate: (MetadataCandidate) -> Unit,
    onClearToFilename: () -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(3.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, KurumiEdge, shape).width(560.dp),
        shape = shape,
        containerColor = KurumiSurface,
        title = {
            Column {
                Text("Fix Match", style = MaterialTheme.typography.titleLarge, color = KurumiText)
                Text(
                    state.targetItem.fileName ?: state.targetItem.parsedTitle, style = MaterialTheme.typography.labelSmall,
                    color = KurumiTextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.query, onValueChange = onQueryChange, label = { Text("Search title") }, singleLine = true,
                    shape = shape, colors = kurumiFieldColors(),
                    trailingIcon = {
                        IconButton(onClick = onSearch) { PixelIcon(painterResource(Res.drawable.px_search), "Search", Modifier.size(20.dp)) }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier.fillMaxWidth().onEnter(onSearch),
                )
                when {
                    state.loading || state.applying -> Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = KurumiRed, strokeWidth = 2.dp)
                    }
                    state.results.isEmpty() -> Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                        Text("No matches found. Try another title or choose \"Use filename\".", style = MaterialTheme.typography.bodySmall, color = KurumiTextDim, textAlign = TextAlign.Center)
                    }
                    else -> LazyColumn(Modifier.fillMaxWidth().height(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.results.distinctBy { it.externalId }, key = { it.externalId }) { c ->
                            Row(
                                Modifier.fillMaxWidth().focusRing(shape).glass().handCursor().clickable { onSelectCandidate(c) }.padding(10.dp),
                            ) {
                                PosterThumbnail(c.posterUrl, c.isSeries, Modifier.size(48.dp, 72.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        buildString { append(c.title); c.year?.let { append(" ($it)") } },
                                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                                        color = KurumiText, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        SmallBadge(c.provider.name, highlight = true)
                                        c.rating?.let { SealStamp(String.format(Locale.US, "%.1f", it), 28.dp) }
                                    }
                                    c.overview?.let {
                                        Spacer(Modifier.height(4.dp))
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiTextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = KurumiRed, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onClearToFilename) { Text("Use filename", color = KurumiTextDim) } },
    )
}
