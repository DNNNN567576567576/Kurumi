package app.kurumi.ui.library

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import coil.compose.AsyncImage
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onPlay: (fileId: String, title: String) -> Unit,
    onOpenBrowser: () -> Unit,
    vm: LibraryViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val fixMatch by vm.fixMatchState.collectAsStateWithLifecycle()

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
                        onClick = {
                            val secId = state.selectedSectionId
                            if (secId != null) vm.scanSection(secId) else vm.scanAll()
                        },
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            SectionFilterBar(
                sections = state.sections,
                selectedSectionId = state.selectedSectionId,
                onSelect = vm::selectSection,
                onAddSection = onOpenBrowser,
            )

            ScanStatusBanner(
                scanState = state.scanState,
                onRetry = vm::scanAll,
            )

            when {
                !state.initialLoadComplete && state.items.isEmpty() -> {
                    EmptyLibraryState(
                        title = "Preparing your library…",
                        subtitle = "Connecting to Google Drive and scanning Kurumi.",
                        loading = true,
                    )
                }
                state.items.isEmpty() && state.scanState is ScanState.Scanning -> {
                    val s = state.scanState as ScanState.Scanning
                    EmptyLibraryState(
                        title = "Scanning ${s.sectionName}…",
                        subtitle = "${s.foldersVisited} folders checked · ${s.videosFound} videos found",
                        loading = true,
                    )
                }
                state.items.isEmpty() -> {
                    EmptyLibraryState(
                        title = "No media indexed yet",
                        subtitle = "Drop movies or shows into G:\\My Drive\\Kurumi (or pick folders from Drive) and tap Scan.",
                        primaryAction = "Scan Drive" to vm::scanAll,
                        secondaryAction = "Browse Drive Folders" to onOpenBrowser,
                    )
                }
                else -> {
                    GroupedLibraryList(
                        state = state,
                        onPlay = onPlay,
                        onFixMatch = vm::openFixMatch,
                    )
                }
            }
        }
    }

    fixMatch?.let { fix ->
        FixMatchDialog(
            state = fix,
            onQueryChange = vm::updateFixMatchQuery,
            onSearch = { vm.searchFixMatch() },
            onSelectCandidate = vm::applyFixMatch,
            onClearToFilename = vm::clearFixMatchToFilename,
            onDismiss = vm::closeFixMatch,
        )
    }
}

@Composable
private fun SectionFilterBar(
    sections: List<LibrarySection>,
    selectedSectionId: String?,
    onSelect: (String?) -> Unit,
    onAddSection: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "__all__") {
            FilterChip(
                selected = selectedSectionId == null,
                onClick = { onSelect(null) },
                label = { Text("All") },
            )
        }
        items(sections, key = { it.folderId }) { section ->
            FilterChip(
                selected = selectedSectionId == section.folderId,
                onClick = { onSelect(section.folderId) },
                label = { Text("${section.name} · ${section.type.displayName}") },
            )
        }
        item(key = "__add__") {
            FilterChip(
                selected = false,
                onClick = onAddSection,
                leadingIcon = {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_plus),
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text("Folders") },
            )
        }
    }
}

@Composable
fun ScanStatusBanner(
    scanState: ScanState,
    onRetry: () -> Unit,
) {
    when (scanState) {
        ScanState.Idle -> Unit
        is ScanState.Scanning -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Scanning ${scanState.sectionName}…",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${scanState.foldersVisited} folders · ${scanState.videosFound} videos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        is ScanState.EnrichingMetadata -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Matching posters & metadata: ${scanState.currentTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${scanState.completed}/${scanState.total}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { scanState.completed.toFloat() / scanState.total.coerceAtLeast(1).toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        is ScanState.Error -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    scanState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun GroupedLibraryList(
    state: LibraryUiState,
    onPlay: (fileId: String, title: String) -> Unit,
    onFixMatch: (MediaItem) -> Unit,
) {
    val expandedShows = remember { mutableStateMapOf<String, Boolean>() }
    val expandedSeasons = remember { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.series.isNotEmpty()) {
            item(key = "header_series") {
                SectionHeader("Shows & Series (${state.series.size})")
            }
            items(state.series, key = { it.item.id }) { showWithSeasons ->
                val showId = showWithSeasons.item.id
                val isExpanded = expandedShows[showId] ?: (state.series.size <= 3)
                SeriesGroupCard(
                    entry = showWithSeasons,
                    expanded = isExpanded,
                    onToggleExpand = { expandedShows[showId] = !isExpanded },
                    onFixMatch = { onFixMatch(showWithSeasons.item) },
                    isSeasonExpanded = { seasonNum ->
                        expandedSeasons["$showId:$seasonNum"] ?: (showWithSeasons.seasons.size == 1)
                    },
                    onToggleSeason = { seasonNum ->
                        val key = "$showId:$seasonNum"
                        val cur = expandedSeasons[key] ?: (showWithSeasons.seasons.size == 1)
                        expandedSeasons[key] = !cur
                    },
                    onPlayEpisode = { ep ->
                        val displayTitle = "${showWithSeasons.item.title} · S%02dE%02d · %s".format(
                            Locale.US,
                            ep.seasonNumber,
                            ep.episodeNumber,
                            ep.title,
                        )
                        onPlay(ep.driveFileId, displayTitle)
                    },
                )
            }
        }

        if (state.movies.isNotEmpty()) {
            item(key = "header_movies") {
                Spacer(Modifier.height(4.dp))
                SectionHeader("Movies (${state.movies.size})")
            }
            items(state.movies, key = { it.item.id }) { movieEntry ->
                MovieCard(
                    item = movieEntry.item,
                    onPlay = {
                        val fileId = movieEntry.item.driveFileId ?: return@MovieCard
                        val title = buildString {
                            append(movieEntry.item.title)
                            movieEntry.item.year?.let { append(" ($it)") }
                        }
                        onPlay(fileId, title)
                    },
                    onFixMatch = { onFixMatch(movieEntry.item) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
fun PosterThumbnail(
    posterUrl: String?,
    isSeries: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.size(width = 64.dp, height = 96.dp),
    ) {
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (isSeries) Icons.Filled.Tv else Icons.Filled.Movie,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SeriesGroupCard(
    entry: MediaItemWithSeasons,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onFixMatch: () -> Unit,
    isSeasonExpanded: (Int) -> Boolean,
    onToggleSeason: (Int) -> Unit,
    onPlayEpisode: (EpisodeItem) -> Unit,
) {
    val show = entry.item
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                PosterThumbnail(posterUrl = show.posterUrl, isSeries = true)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(show.title)
                            show.year?.let { append(" ($it)") }
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (show.genres.isNotEmpty()) {
                        Text(
                            text = show.genres.take(3).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    show.overview?.let { overview ->
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = overview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    MetaBadgesRow(
                        typeBadge = show.type.displayName,
                        rating = show.rating,
                        resolution = show.resolution,
                        releaseGroup = show.releaseGroup,
                        hasSubtitles = false,
                        extraText = "${entry.seasonCount} ${if (entry.seasonCount == 1) "season" else "seasons"} · ${entry.episodeCount} ${if (entry.episodeCount == 1) "ep" else "eps"}",
                    )
                }
                IconButton(onClick = onFixMatch, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Fix match",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.45f)),
                ) {
                    entry.seasons.forEach { season ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        SeasonBlock(
                            season = season,
                            expanded = isSeasonExpanded(season.seasonNumber),
                            onToggle = { onToggleSeason(season.seasonNumber) },
                            onPlayEpisode = onPlayEpisode,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonBlock(
    season: SeasonGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPlayEpisode: (EpisodeItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${season.name} (${season.episodes.size})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                season.episodes.forEach { ep ->
                    EpisodeRow(ep = ep, onPlay = { onPlayEpisode(ep) })
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    ep: EpisodeItem,
    onPlay: () -> Unit,
) {
    val epLabel = if (ep.endEpisodeNumber != null) {
        "E%02d-E%02d".format(Locale.US, ep.episodeNumber, ep.endEpisodeNumber)
    } else {
        "E%02d".format(Locale.US, ep.episodeNumber)
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onPlay),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            if (ep.stillUrl != null) {
                Box(
                    modifier = Modifier
                        .size(width = 88.dp, height = 50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    AsyncImage(
                        model = ep.stillUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(topStart = 8.dp, bottomEnd = 6.dp),
                        modifier = Modifier.align(Alignment.TopStart),
                    ) {
                        Text(
                            text = epLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        text = epLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        },
        headlineContent = {
            Text(
                text = ep.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ep.overview?.let { overview ->
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } ?: Text(
                    text = ep.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MetaBadgesRow(
                    typeBadge = null,
                    rating = null,
                    resolution = ep.resolution,
                    releaseGroup = ep.releaseGroup,
                    hasSubtitles = ep.sidecarSubtitles.isNotEmpty(),
                    extraText = ep.fileSize?.let(::formatSize),
                )
            }
        },
        trailingContent = {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Play",
                tint = MaterialTheme.colorScheme.primary,
            )
        },
    )
}

@Composable
private fun MovieCard(
    item: MediaItem,
    onPlay: () -> Unit,
    onFixMatch: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            PosterThumbnail(posterUrl = item.posterUrl, isSeries = false)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(item.title)
                        item.year?.let { append(" ($it)") }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.genres.isNotEmpty()) {
                    Text(
                        text = item.genres.take(3).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                item.overview?.let { overview ->
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } ?: item.fileName?.let { raw ->
                    Text(
                        text = raw,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                MetaBadgesRow(
                    typeBadge = item.type.displayName,
                    rating = item.rating,
                    resolution = item.resolution,
                    releaseGroup = item.releaseGroup,
                    hasSubtitles = item.sidecarSubtitles.isNotEmpty(),
                    extraText = item.fileSize?.let(::formatSize),
                )
            }
            IconButton(onClick = onFixMatch, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Fix match",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "Play",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Fix Match", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = state.targetItem.fileName ?: state.targetItem.parsedTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    label = { Text("Search title") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = onSearch) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_search),
                                contentDescription = "Search",
                                filterQuality = FilterQuality.None,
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
                            CircularProgressIndicator(strokeWidth = 2.dp)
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
                                "No matches found. Try another title or tap \"Use Filename\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.background,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectCandidate(candidate) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        PosterThumbnail(
                                            posterUrl = candidate.posterUrl,
                                            isSeries = candidate.isSeries,
                                            modifier = Modifier.size(width = 48.dp, height = 72.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = buildString {
                                                    append(candidate.title)
                                                    candidate.year?.let { append(" ($it)") }
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                SmallBadge(candidate.provider.name, highlight = true)
                                                candidate.rating?.let { r ->
                                                    Text(
                                                        text = String.format(Locale.US, "★ %.1f", r),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFFFFC107),
                                                    )
                                                }
                                            }
                                            candidate.overview?.let { ov ->
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = ov,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        dismissButton = {
            TextButton(onClick = onClearToFilename) {
                Text("Use Filename (Unmatch)")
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        typeBadge?.let { SmallBadge(it, highlight = true) }
        rating?.let { r ->
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF2B2308),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                        tint = Color(0xFFFFC107),
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", r),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFC107),
                    )
                }
            }
        }
        resolution?.uppercase()?.let { SmallBadge(it) }
        releaseGroup?.let { SmallBadge(it) }
        if (hasSubtitles) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        Icons.Filled.Subtitles,
                        contentDescription = "Sidecar subtitles available",
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "CC",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        extraText?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

@Composable
fun SmallBadge(text: String, highlight: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (highlight) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.background
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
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
                bitmap = ImageBitmap.imageResource(
                    if (loading) R.drawable.kurumi_sprite_cat else R.drawable.kurumi_expr_sleep,
                ),
                contentDescription = null,
                filterQuality = FilterQuality.None,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(112.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        RoundedCornerShape(16.dp),
                    ),
            )
            if (loading) {
                CircularProgressIndicator(strokeWidth = 2.dp)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            primaryAction?.let { (label, onClick) ->
                Spacer(Modifier.height(4.dp))
                Button(onClick = onClick) { Text(label) }
            }
            secondaryAction?.let { (label, onClick) ->
                OutlinedButton(onClick = onClick) { Text(label) }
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
