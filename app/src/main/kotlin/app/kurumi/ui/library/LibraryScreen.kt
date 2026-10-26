package app.kurumi.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.SeasonGroup
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.LibraryUiState
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.ui.KurumiWordmark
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { KurumiWordmark(24) },
                actions = {
                    IconButton(onClick = onOpenBrowser) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = "Browse Drive folders")
                    }
                    IconButton(
                        onClick = {
                            val secId = state.selectedSectionId
                            if (secId != null) vm.scanSection(secId) else vm.scanAll()
                        },
                        enabled = state.scanState !is ScanState.Scanning,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Scan library")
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
                    )
                }
            }
        }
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
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text("Folders") },
            )
        }
    }
}

@Composable
private fun ScanStatusBanner(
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
private fun SeriesGroupCard(
    entry: MediaItemWithSeasons,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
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
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(46.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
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
                    Spacer(Modifier.height(4.dp))
                    MetaBadgesRow(
                        typeBadge = show.type.displayName,
                        resolution = show.resolution,
                        releaseGroup = show.releaseGroup,
                        hasSubtitles = false,
                        extraText = "${entry.seasonCount} ${if (entry.seasonCount == 1) "season" else "seasons"} · ${entry.episodeCount} ${if (entry.episodeCount == 1) "episode" else "episodes"}",
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                )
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
                Text(
                    text = ep.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MetaBadgesRow(
                    typeBadge = null,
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
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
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
                item.fileName?.let { raw ->
                    Text(
                        text = raw,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                MetaBadgesRow(
                    typeBadge = item.type.displayName,
                    resolution = item.resolution,
                    releaseGroup = item.releaseGroup,
                    hasSubtitles = item.sidecarSubtitles.isNotEmpty(),
                    extraText = item.fileSize?.let(::formatSize),
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Play",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaBadgesRow(
    typeBadge: String?,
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
private fun SmallBadge(text: String, highlight: Boolean = false) {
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
private fun EmptyLibraryState(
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
            if (loading) {
                androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp)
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

private fun formatSize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return String.format(Locale.US, if (i >= 3) "%.2f %s" else "%.0f %s", v, units[i])
}
