package app.kurumi.ui.library

import androidx.compose.material3.OutlinedTextFieldDefaults
import app.kurumi.ui.theme.*

import app.kurumi.ui.PixelIcon

import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.R
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.SeasonGroup
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.FixMatchUiState
import app.kurumi.core.ui.LibraryUiState
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.ui.KurumiWordmark
import app.kurumi.ui.theme.ShimmerImage
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

@Composable
fun ScanStatusBanner(
    scanState: ScanState,
    onRetry: () -> Unit,
) {
    when (scanState) {
        ScanState.Idle -> Unit
        is ScanState.Scanning -> {
            BannerCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Scanning ${scanState.sectionName}…",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = KurumiText,
                    )
                    Text(
                        "${scanState.foldersVisited} folders · ${scanState.videosFound} videos",
                        style = MaterialTheme.typography.labelMedium,
                        color = KurumiTextDim,
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    color = KurumiRed,
                    trackColor = KurumiEdge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
        }
        is ScanState.EnrichingMetadata -> {
            BannerCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Matching posters: ${scanState.currentTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = KurumiText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${scanState.completed}/${scanState.total}",
                        style = MaterialTheme.typography.labelMedium,
                        color = KurumiTextDim,
                    )
                }
                Spacer(Modifier.height(10.dp))
                GradientProgress(
                    fraction = scanState.completed.toFloat() / scanState.total.coerceAtLeast(1).toFloat(),
                )
            }
        }
        is ScanState.Error -> {
            BannerCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        scanState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = KurumiError,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) {
                        Text("Retry", color = KurumiRed, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glass(RoundedCornerShape(18.dp), solid = true)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
fun PosterThumbnail(
    posterUrl: String?,
    isSeries: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 96.dp)
            .clip(shape)
            .background(KurumiSurface)
            .border(1.dp, KurumiEdge, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (posterUrl != null) {
            ShimmerImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            PixelIcon(
                painter = painterResource(if (isSeries) R.drawable.px_tv else R.drawable.px_video),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
        }
    }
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
    val dialogShape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, KurumiEdge, dialogShape),
        shape = dialogShape,
        containerColor = KurumiPanel.copy(alpha = 0.92f),
        title = {
            Column {
                Text("Fix Match", style = MaterialTheme.typography.titleLarge, color = KurumiText)
                Text(
                    text = state.targetItem.fileName ?: state.targetItem.parsedTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = KurumiTextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    label = { Text("Search title") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = KurumiRed,
                        unfocusedBorderColor = KurumiEdge,
                        focusedLabelColor = KurumiRed,
                        unfocusedLabelColor = KurumiTextDim,
                        focusedTextColor = KurumiText,
                        unfocusedTextColor = KurumiText,
                        cursorColor = KurumiRed,
                    ),
                    trailingIcon = {
                        IconButton(onClick = onSearch) {
                            PixelIcon(
                                painter = painterResource(R.drawable.px_search),
                                contentDescription = "Search",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )

                when {
                    state.loading || state.applying -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = KurumiRed, strokeWidth = 2.dp)
                        }
                    }
                    state.results.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "No matches found. Try another title or tap \"Use filename\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = KurumiTextDim,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.results, key = { it.externalId }) { candidate ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .glass(RoundedCornerShape(18.dp), solid = true)
                                        .clickable { onSelectCandidate(candidate) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    PosterThumbnail(
                                        posterUrl = candidate.posterUrl,
                                        isSeries = candidate.isSeries,
                                        modifier = Modifier.size(width = 48.dp, height = 72.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = buildString {
                                                append(candidate.title)
                                                candidate.year?.let { append(" ($it)") }
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = KurumiText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SmallBadge(candidate.provider.name, highlight = true)
                                            candidate.rating?.let { r ->
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    PixelIcon(
                                                        painter = painterResource(R.drawable.px_star),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f", r),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = KurumiText,
                                                    )
                                                }
                                            }
                                        }
                                        candidate.overview?.let { ov ->
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = ov,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KurumiTextDim,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = KurumiRed, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onClearToFilename) {
                Text("Use filename", color = KurumiTextDim)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaBadgesRow(
    typeBadge: String?,
    rating: Double?,
    resolution: String?,
    releaseGroup: String?,
    hasSubtitles: Boolean,
    extraText: String?,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        typeBadge?.let { SmallBadge(it, highlight = true) }
        rating?.let { r ->
            GlassBadge {
                PixelIcon(
                    painter = painterResource(R.drawable.px_star),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = String.format(Locale.US, "%.1f", r),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = KurumiText,
                )
            }
        }
        resolution?.uppercase()?.let { SmallBadge(it) }
        releaseGroup?.let { SmallBadge(it) }
        if (hasSubtitles) {
            GlassBadge {
                PixelIcon(
                    painter = painterResource(R.drawable.px_badge_captions),
                    contentDescription = "Sidecar subtitles available",
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "CC",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = KurumiTextDim,
                )
            }
        }
        extraText?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = KurumiTextDim,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

@Composable
fun SmallBadge(text: String, highlight: Boolean = false) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (highlight) KurumiAccentSoft else KurumiTextDim,
        modifier = Modifier
            .clip(shape)
            .background(if (highlight) KurumiChipSelected else KurumiGlassFill)
            .border(1.dp, if (highlight) KurumiEdge else KurumiEdge, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun EmptyLibraryState(
    title: String,
    subtitle: String,
    loading: Boolean = false,
    primaryAction: Pair<String, () -> Unit>? = null,
    secondaryAction: Pair<String, () -> Unit>? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(
                    if (loading) R.drawable.kurumi_sitting_art else R.drawable.kurumi_expr_sleep,
                ),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, KurumiEdge, RoundedCornerShape(10.dp)),
            )
            if (loading) {
                CircularProgressIndicator(color = KurumiRed, trackColor = KurumiEdge, strokeWidth = 2.dp)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = KurumiText,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = KurumiTextDim,
                textAlign = TextAlign.Center,
            )
            primaryAction?.let { (label, onClick) ->
                Spacer(Modifier.height(6.dp))
                GradientButton(text = label, onClick = onClick)
            }
            secondaryAction?.let { (label, onClick) ->
                GlassPill(onClick = onClick) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = KurumiText)
                }
            }
        }
    }
}

fun formatSize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return String.format(Locale.US, if (i >= 3) "%.2f %s" else "%.0f %s", v, units[i])
}
