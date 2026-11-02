package app.kurumi.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.R
import app.kurumi.core.model.ContinueWatchingEntry
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.DetailsUiState
import app.kurumi.core.ui.HomeRow
import app.kurumi.core.ui.LibraryUiState
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.ui.KurumiWordmark
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.library.EmptyLibraryState
import app.kurumi.ui.library.ScanStatusBanner
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.GradientProgress
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiEdgeSoft
import app.kurumi.ui.theme.KurumiPanelSolid
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.PixelFont
import app.kurumi.ui.theme.SectionTitle
import app.kurumi.ui.theme.glass
import coil.compose.AsyncImage
import java.util.Locale

@Composable
fun HomeScreen(
    vm: LibraryViewModel,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                KurumiWordmark(26)
                GlassCircle(size = 42.dp, onClick = { if (canScan) vm.scanAll() }) {
                    PixelIcon(
                        painter = painterResource(R.drawable.px_reload),
                        contentDescription = "Scan library",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            ScanStatusBanner(
                scanState = state.scanState,
                onRetry = vm::scanAll,
            )

            when {
                !state.initialLoadComplete && state.allItems.isEmpty() -> {
                    EmptyLibraryState(
                        title = "Preparing your library…",
                        subtitle = "Connecting to your cloud and scanning for media.",
                        loading = true,
                    )
                }
                state.allItems.isEmpty() && state.scanState is ScanState.Scanning -> {
                    val s = state.scanState as ScanState.Scanning
                    EmptyLibraryState(
                        title = "Scanning ${s.sectionName}…",
                        subtitle = "${s.foldersVisited} folders checked · ${s.videosFound} videos found",
                        loading = true,
                    )
                }
                state.allItems.isEmpty() -> {
                    EmptyLibraryState(
                        title = "No media indexed yet",
                        subtitle = "Add movies or shows to your cloud folder, then scan.",
                        primaryAction = "Scan now" to vm::scanAll,
                        secondaryAction = "Browse folders" to onOpenBrowser,
                    )
                }
                else -> {
                    HomeContent(
                        state = state,
                        onOpenDetails = onOpenDetails,
                        onPlay = onPlay,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: LibraryUiState,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        state.heroItem?.let { hero ->
            item(key = "hero_${hero.item.id}") {
                HeroBanner(
                    entry = hero,
                    onPlay = {
                        val detailsState = DetailsUiState(entry = hero, progressByFileId = state.progressByFileId)
                        val target = detailsState.primaryPlayTarget ?: return@HeroBanner
                        onPlay(target.driveFileId, target.displayTitle)
                    },
                    onDetails = { onOpenDetails(hero.item.id) },
                )
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item(key = "row_continue_watching") {
                ContinueWatchingRow(
                    entries = state.continueWatching,
                    onPlay = { cw -> onPlay(cw.playFileId, cw.playTitle) },
                    onOpenDetails = { cw -> onOpenDetails(cw.item.id) },
                )
            }
        }

        items(state.homeRows, key = { it.id }) { row ->
            PosterRowSection(
                row = row,
                state = state,
                onOpenDetails = onOpenDetails,
            )
        }
    }
}

@Composable
private fun HeroBanner(
    entry: MediaItemWithSeasons,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
) {
    val item = entry.item
    val imageUrl = item.backdropUrl ?: item.posterUrl
    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(340.dp)
            .clip(shape)
            .background(KurumiPanelSolid)
            .border(1.dp, KurumiEdge, shape)
            .clickable(onClick = onDetails),
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x330B0714),
                            Color(0x990B0714),
                            Color(0xF20B0714),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassBadge {
                    Text(
                        text = item.type.displayName.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = KurumiRed,
                    )
                }
                item.year?.let { year ->
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = KurumiTextDim,
                    )
                }
                item.rating?.let { rating ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelIcon(
                            painter = painterResource(R.drawable.px_star),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "%.1f".format(Locale.US, rating),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = KurumiText,
                        )
                    }
                }
                if (item.genres.isNotEmpty()) {
                    Text(
                        text = item.genres.take(2).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = KurumiTextDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = item.title,
                fontFamily = PixelFont,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            item.overview?.let { overview ->
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = KurumiTextDim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradientButton(text = "Play", onClick = onPlay, icon = R.drawable.px_play)
                GlassPill(onClick = onDetails) {
                    Text(
                        "Details",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = KurumiText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingRow(
    entries: List<ContinueWatchingEntry>,
    onPlay: (ContinueWatchingEntry) -> Unit,
    onOpenDetails: (ContinueWatchingEntry) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Continue Watching", Modifier.padding(horizontal = 16.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(entries, key = { "${it.item.id}:${it.playFileId}" }) { cw ->
                ContinueWatchingCard(
                    entry = cw,
                    onPlay = { onPlay(cw) },
                    onOpenDetails = { onOpenDetails(cw) },
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: ContinueWatchingEntry,
    onPlay: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val thumbUrl = entry.episode?.stillUrl ?: entry.item.backdropUrl ?: entry.item.posterUrl
    val subtitle = entry.episode?.let { ep ->
        "S%02dE%02d · %s".format(Locale.US, ep.seasonNumber, ep.episodeNumber, ep.title)
    } ?: entry.item.year?.toString().orEmpty()

    Column(
        modifier = Modifier
            .width(250.dp)
            .glass(RoundedCornerShape(20.dp), solid = true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(138.dp)
                .clickable(onClick = onPlay),
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = entry.item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(Color(0x220B0714), Color(0x990B0714))),
                    ),
            )
            GlassCircle(
                size = 46.dp,
                onClick = onPlay,
                modifier = Modifier.align(Alignment.Center),
            ) {
                PixelIcon(
                    painter = painterResource(R.drawable.px_play),
                    contentDescription = "Resume",
                    modifier = Modifier.size(24.dp),
                )
            }
            if (entry.progress.fraction > 0f) {
                GradientProgress(
                    fraction = entry.progress.fraction,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenDetails)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Text(
                text = entry.item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = KurumiText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = KurumiTextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PosterRowSection(
    row: HomeRow,
    state: LibraryUiState,
    onOpenDetails: (itemId: String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(row.title, Modifier.padding(horizontal = 16.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(row.items, key = { "${row.id}_${it.item.id}" }) { entry ->
                val fid = entry.item.driveFileId
                val prog = if (fid != null) state.progressByFileId[fid]?.fraction ?: 0f else 0f
                PosterCard(
                    entry = entry,
                    progressFraction = prog,
                    onClick = { onOpenDetails(entry.item.id) },
                )
            }
        }
    }
}

@Composable
fun PosterCard(
    entry: MediaItemWithSeasons,
    progressFraction: Float = 0f,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val item = entry.item
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .width(130.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(194.dp)
                .clip(shape)
                .background(KurumiPanelSolid)
                .border(1.dp, KurumiEdgeSoft, shape),
        ) {
            if (item.posterUrl != null) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelIcon(
                        painter = painterResource(if (item.isSeries) R.drawable.px_tv else R.drawable.px_video),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = KurumiTextDim,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            item.rating?.let { rating ->
                GlassBadge(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    PixelIcon(
                        painter = painterResource(R.drawable.px_star),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "%.1f".format(Locale.US, rating),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = KurumiText,
                    )
                }
            }

            if (progressFraction > 0.02f && progressFraction < 0.99f) {
                GradientProgress(
                    fraction = progressFraction,
                    height = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = KurumiText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = buildString {
                item.year?.let { append(it) }
                if (item.isSeries) {
                    if (isNotEmpty()) append(" · ")
                    append("${entry.episodeCount} ep")
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = KurumiTextDim,
            maxLines = 1,
        )
    }
}
