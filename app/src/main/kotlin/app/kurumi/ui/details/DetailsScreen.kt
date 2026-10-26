package app.kurumi.ui.details

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import app.kurumi.R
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.model.CastMember
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.ui.DetailsUiState
import app.kurumi.core.ui.DetailsViewModel
import app.kurumi.ui.library.FixMatchDialog
import app.kurumi.ui.library.MetaBadgesRow
import app.kurumi.ui.library.PosterThumbnail
import app.kurumi.ui.library.SmallBadge
import app.kurumi.ui.library.formatSize
import app.kurumi.ui.theme.KurumiRed
import coil.compose.AsyncImage
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailsScreen(
    itemId: String,
    onPlay: (fileId: String, title: String) -> Unit,
    onBack: () -> Unit,
    vm: DetailsViewModel = koinViewModel(key = itemId) { parametersOf(itemId) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val fixMatch by vm.fixMatchState.collectAsStateWithLifecycle()
    val entry = state.entry

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = entry?.item?.title.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_back),
                            contentDescription = "Back",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::openFixMatch) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_gear),
                            contentDescription = "Fix Match",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        if (entry == null) {
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = KurumiRed)
            }
        } else {
            val item = entry.item
            val playTarget = state.primaryPlayTarget

            LazyColumn(
                contentPadding = PaddingValues(bottom = 48.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Hero Backdrop + Poster Header
                item(key = "header") {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val backdrop = item.backdropUrl ?: item.posterUrl
                        if (backdrop != null) {
                            AsyncImage(
                                model = backdrop,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.35f),
                                            Color.Black.copy(alpha = 0.65f),
                                            MaterialTheme.colorScheme.background,
                                        ),
                                    ),
                                ),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 120.dp, start = 16.dp, end = 16.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            PosterThumbnail(
                                posterUrl = item.posterUrl,
                                isSeries = item.isSeries,
                                modifier = Modifier.size(width = 104.dp, height = 156.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    SmallBadge(item.type.displayName, highlight = true)
                                    item.year?.let { SmallBadge(it.toString()) }
                                    item.runtimeMinutes?.let { SmallBadge("${it}m") }
                                    item.resolution?.uppercase()?.let { SmallBadge(it) }
                                    item.rating?.let { rating ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Image(
                                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_star),
                                                contentDescription = null,
                                                filterQuality = FilterQuality.None,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = "%.1f".format(Locale.US, rating),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFFC107),
                                            )
                                        }
                                    }
                                }
                                if (item.genres.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = item.genres.joinToString(" · "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Action Buttons (Play / Resume + Mark Watched + Fix Match)
                item(key = "actions") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (playTarget != null) {
                            Button(
                                onClick = { onPlay(playTarget.driveFileId, playTarget.displayTitle) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KurumiRed,
                                    contentColor = Color(0xFF12071F),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Image(
                                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_cat_head),
                                    contentDescription = null,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = playTarget.buttonLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            if (playTarget.progressFraction > 0.02f) {
                                LinearProgressIndicator(
                                    progress = { playTarget.progressFraction },
                                    color = KurumiRed,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = vm::toggleItemWatched,
                                modifier = Modifier.weight(1f),
                            ) {
                                Image(
                                    bitmap = ImageBitmap.imageResource(if (state.isAllWatched) R.drawable.kurumi_expr_happy else R.drawable.kurumi_expr_question),
                                    contentDescription = null,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (state.isAllWatched) "Watched" else "Mark Watched",
                                    fontFamily = FontFamily.Monospace,
                                )
                            }

                            OutlinedButton(
                                onClick = vm::openFixMatch,
                                modifier = Modifier.weight(1f),
                            ) {
                                Image(
                                    bitmap = ImageBitmap.imageResource(R.drawable.pixel_gear),
                                    contentDescription = null,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Fix Match", fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }

                // Overview
                item.overview?.let { overview ->
                    item(key = "overview") {
                        Text(
                            text = overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                // Cast Row
                if (item.cast.isNotEmpty()) {
                    item(key = "cast") {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Cast",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(item.cast, key = { "${it.name}_${it.character}" }) { member ->
                                    CastCard(member)
                                }
                            }
                        }
                    }
                }

                // Season Selector & Episode List for Series
                if (item.isSeries && entry.seasons.isNotEmpty()) {
                    item(key = "season_selector") {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Episodes (${entry.episodeCount})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(entry.seasons, key = { it.seasonNumber }) { season ->
                                    FilterChip(
                                        selected = state.selectedSeason?.seasonNumber == season.seasonNumber,
                                        onClick = { vm.selectSeason(season.seasonNumber) },
                                        label = { Text("${season.name} (${season.episodes.size})") },
                                    )
                                }
                            }
                        }
                    }

                    val episodes = state.selectedSeason?.episodes.orEmpty()
                    items(episodes, key = { it.driveFileId }) { ep ->
                        val prog = state.progressByFileId[ep.driveFileId]
                        DetailsEpisodeCard(
                            ep = ep,
                            progress = prog,
                            onPlay = {
                                val displayTitle = DetailsUiState.formatEpisodeDisplayTitle(item.title, ep)
                                onPlay(ep.driveFileId, displayTitle)
                            },
                            onToggleWatched = { vm.toggleEpisodeWatched(ep) },
                        )
                    }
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
private fun CastCard(member: CastMember) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(84.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(64.dp),
        ) {
            if (member.photoUrl != null) {
                AsyncImage(
                    model = member.photoUrl,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = member.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        member.character?.let { role ->
            Text(
                text = role,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailsEpisodeCard(
    ep: EpisodeItem,
    progress: WatchProgress?,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
) {
    val epLabel = if (ep.endEpisodeNumber != null) {
        "E%02d-E%02d".format(Locale.US, ep.episodeNumber, ep.endEpisodeNumber)
    } else {
        "E%02d".format(Locale.US, ep.episodeNumber)
    }
    val completed = progress?.completed == true
    val fraction = progress?.fraction ?: 0f

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onPlay),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 112.dp, height = 64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    if (ep.stillUrl != null) {
                        AsyncImage(
                            model = ep.stillUrl,
                            contentDescription = ep.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(bottomEnd = 6.dp),
                        modifier = Modifier.align(Alignment.TopStart),
                    ) {
                        Text(
                            text = epLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_play),
                        contentDescription = "Play",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(24.dp),
                    )
                    if (fraction > 0.02f) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = KurumiRed,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.BottomCenter),
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ep.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ep.overview?.let { ov ->
                        Text(
                            text = ov,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    MetaBadgesRow(
                        typeBadge = null,
                        rating = null,
                        resolution = ep.resolution,
                        releaseGroup = ep.releaseGroup,
                        hasSubtitles = ep.sidecarSubtitles.isNotEmpty(),
                        extraText = ep.fileSize?.let(::formatSize),
                    )
                }

                IconButton(onClick = onToggleWatched) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = if (completed) "Watched" else "Mark watched",
                        tint = if (completed) KurumiRed else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    )
                }
            }
        }
    }
}
