package app.kurumi.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import app.kurumi.ui.library.EmptyLibraryState
import app.kurumi.ui.library.ScanStatusBanner
import app.kurumi.ui.theme.KurumiRed
import coil.compose.AsyncImage
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: LibraryViewModel,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { KurumiWordmark(24) },
                actions = {
                    IconButton(onClick = onOpenBrowser) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_folder),
                            contentDescription = "Browse Drive folders",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = vm::scanAll,
                        enabled = state.scanState == ScanState.Idle || state.scanState is ScanState.Error,
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_refresh),
                            contentDescription = "Scan library",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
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
                        subtitle = "Connecting to Google Drive and scanning Kurumi.",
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
                        subtitle = "Drop movies or shows into G:\\My Drive\\Kurumi (or pick folders from Drive) and tap Scan.",
                        primaryAction = "Scan Drive" to vm::scanAll,
                        secondaryAction = "Browse Drive Folders" to onOpenBrowser,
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
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clickable(onClick = onDetails),
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }

        // Gradient vignette overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Black.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = KurumiRed,
                ) {
                    Text(
                        text = item.type.displayName.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                item.year?.let { year ->
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE0E0E0),
                    )
                }
                item.rating?.let { rating ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFC107),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "%.1f".format(Locale.US, rating),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFC107),
                        )
                    }
                }
                if (item.genres.isNotEmpty()) {
                    Text(
                        text = item.genres.take(3).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFBDBDBD),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            item.overview?.let { overview ->
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD6D6D6),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KurumiRed,
                        contentColor = Color(0xFF12071F),
                    ),
                ) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_play),
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Play", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }

                OutlinedButton(onClick = onDetails) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_info),
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Details", fontFamily = FontFamily.Monospace)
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Image(
                bitmap = ImageBitmap.imageResource(R.drawable.kurumi_expr_wink),
                contentDescription = null,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Continue Watching",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .width(220.dp)
            .border(1.dp, KurumiRed.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onPlay),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .background(MaterialTheme.colorScheme.background),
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
                        .background(Color.Black.copy(alpha = 0.25f)),
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_play),
                        contentDescription = "Resume",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(24.dp),
                    )
                }
                if (entry.progress.fraction > 0f) {
                    LinearProgressIndicator(
                        progress = { entry.progress.fraction },
                        color = KurumiRed,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(Alignment.BottomCenter),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDetails)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_info),
                    contentDescription = "Details",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(18.dp),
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
    val iconRes = when {
        row.title.contains("Movie", ignoreCase = true) -> R.drawable.pixel_cat_head
        row.title.contains("TV", ignoreCase = true) || row.title.contains("Series", ignoreCase = true) -> R.drawable.pixel_tv
        else -> R.drawable.pixel_book
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Image(
                bitmap = ImageBitmap.imageResource(iconRes),
                contentDescription = null,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    Column(
        modifier = modifier
            .width(126.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, KurumiRed.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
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
                    Image(
                        bitmap = ImageBitmap.imageResource(if (item.isSeries) R.drawable.pixel_tv else R.drawable.pixel_cat_head),
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            item.rating?.let { rating ->
                Surface(
                    shape = RoundedCornerShape(bottomStart = 8.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_star),
                            contentDescription = null,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "%.1f".format(Locale.US, rating),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }

            if (progressFraction > 0.02f && progressFraction < 0.99f) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = KurumiRed,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
