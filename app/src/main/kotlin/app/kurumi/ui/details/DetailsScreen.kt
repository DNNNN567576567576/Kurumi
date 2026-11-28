package app.kurumi.ui.details

import app.kurumi.ui.res.*
import androidx.compose.ui.draw.alpha

import app.kurumi.ui.PixelIcon

import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.imageResource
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.model.CastMember
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.ui.DetailsUiState
import app.kurumi.core.ui.DetailsViewModel
import app.kurumi.ui.library.FixMatchDialog
import app.kurumi.ui.library.MetaBadgesRow
import app.kurumi.ui.library.SmallBadge
import app.kurumi.ui.library.formatSize
import app.kurumi.ui.theme.sharedPoster
import app.kurumi.ui.theme.ClockDial
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.KurumiDisplay
import app.kurumi.ui.theme.KurumiViolet
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.SealStamp
import app.kurumi.ui.theme.ShimmerImage
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.VhsBox
import app.kurumi.ui.theme.catalogNo
import app.kurumi.ui.theme.spineColorFor
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GradientProgress
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.fadeIntoAurora
import app.kurumi.ui.theme.navBarInset
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.SectionTitle
import app.kurumi.ui.theme.glass
import coil3.compose.AsyncImage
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

    Scaffold(containerColor = Color.Transparent) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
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
                contentPadding = PaddingValues(bottom = 48.dp + navBarInset()),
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
                                colorFilter = app.kurumi.ui.theme.KurumiDuotone,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(320.dp)
                                    .fadeIntoAurora(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.4f to KurumiBg.copy(alpha = 0.3f),
                                        0.75f to KurumiBg.copy(alpha = 0.45f),
                                        1f to Color.Transparent,
                                    ),
                                ),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 150.dp, start = 20.dp, end = 20.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            VhsBox(
                                modifier = Modifier
                                    .size(width = 118.dp, height = 168.dp)
                                    .sharedPoster(item.id),
                                spineColor = spineColorFor(item.id),
                                spineText = catalogNo(item.id),
                            ) {
                                if (item.posterUrl != null) {
                                    ShimmerImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    PixelIcon(
                                        painter = painterResource(if (item.isSeries) Res.drawable.px_tv else Res.drawable.px_video),
                                        contentDescription = null,
                                        modifier = Modifier.align(Alignment.Center).size(28.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontSize = 26.sp,
                                    lineHeight = 32.sp,
                                    color = KurumiText,
                                )
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    GlassBadge { Text(item.type.displayName.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = KurumiRed) }
                                    item.year?.let { GlassBadge { Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
                                    item.runtimeMinutes?.let { GlassBadge { Text("${it}M", style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
                                    item.resolution?.uppercase(Locale.US)?.let { GlassBadge { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
                                    item.rating?.let { SealStamp("%.1f".format(Locale.US, it), 36.dp) }
                                }
                                if (item.genres.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    OsdText(item.genres.joinToString(" · ").uppercase(Locale.US), KurumiTextDim)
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
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (playTarget != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VcrKey(
                                    label = "▶ ${playTarget.buttonLabel}",
                                    onClick = { onPlay(playTarget.driveFileId, playTarget.displayTitle) },
                                    modifier = Modifier.weight(1f),
                                )
                                if (playTarget.progressFraction > 0.02f) {
                                    Spacer(Modifier.width(10.dp))
                                    ClockDial(playTarget.progressFraction, 30.dp)
                                }
                            }
                        }

                        app.kurumi.ui.library.TitleListActions(item)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            VcrKey(
                                label = if (state.isAllWatched) "Watched" else "Mark watched",
                                onClick = vm::toggleItemWatched,
                                modifier = Modifier.weight(1f),
                                icon = painterResource(if (state.isAllWatched) Res.drawable.px_check else Res.drawable.px_plus),
                                primary = false,
                            )
                            VcrKey(
                                label = "Fix match",
                                onClick = vm::openFixMatch,
                                modifier = Modifier.weight(1f),
                                icon = painterResource(Res.drawable.px_settings_cog),
                                primary = false,
                            )
                        }
                    }
                }

                // Overview
                item.overview?.let { overview ->
                    item(key = "overview") {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionTitle("Story")
                            Text(text = overview, style = MaterialTheme.typography.bodyMedium, color = KurumiText.copy(alpha = 0.85f))
                        }
                    }
                }

                // Cast Row
                if (item.cast.isNotEmpty()) {
                    item(key = "cast") {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SectionTitle("Cast", modifier = Modifier.padding(horizontal = 20.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(item.cast.distinctBy { "${it.name}_${it.character}" }, key = { "${it.name}_${it.character}" }) { member ->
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
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SectionTitle("Episodes (${entry.episodeCount})", modifier = Modifier.padding(horizontal = 20.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(entry.seasons.distinctBy { it.seasonNumber }, key = { it.seasonNumber }) { season ->
                                    KurumiChip(
                                        label = "${season.name} (${season.episodes.size})",
                                        selected = state.selectedSeason?.seasonNumber == season.seasonNumber,
                                        onClick = { vm.selectSeason(season.seasonNumber) },
                                    )
                                }
                            }
                        }
                    }

                    val episodes = state.selectedSeason?.episodes.orEmpty()
                    items(episodes.distinctBy { it.driveFileId }, key = { it.driveFileId }) { ep ->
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
            // Keeps the floating buttons readable when content scrolls underneath them.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(Brush.verticalGradient(listOf(KurumiBg.copy(alpha = 0.6f), Color.Transparent))),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassCircle(size = 40.dp, onClick = onBack) {
                    PixelIcon(
                        painter = painterResource(Res.drawable.px_arrow_left),
                        contentDescription = "Back",
                        modifier = Modifier.size(22.dp),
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
private fun CastCard(member: CastMember) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(88.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(KurumiSurface)
                .border(2.dp, KurumiViolet, CircleShape),
        ) {
            if (member.photoUrl != null) {
                AsyncImage(
                    model = member.photoUrl,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    colorFilter = app.kurumi.ui.theme.KurumiDuotone,
                    error = painterResource(Res.drawable.px_user),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                PixelIcon(
                    painter = painterResource(Res.drawable.px_user),
                    contentDescription = null,
                    tint = KurumiTextDim,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = member.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = KurumiText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        member.character?.let { role ->
            Text(
                text = role,
                style = MaterialTheme.typography.labelSmall,
                color = KurumiTextDim,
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

    val cardShape = RoundedCornerShape(2.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .glass(cardShape)
            .clickable(onClick = onPlay),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 112.dp, height = 63.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(KurumiBg),
            ) {
                if (ep.stillUrl != null) {
                    AsyncImage(
                        model = ep.stillUrl,
                        contentDescription = ep.title,
                        contentScale = ContentScale.Crop,
                        colorFilter = app.kurumi.ui.theme.KurumiDuotone,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                PixelIcon(
                    painter = painterResource(Res.drawable.px_play),
                    contentDescription = "Play",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(24.dp),
                )
                if (fraction > 0.02f) {
                    GradientProgress(
                        fraction = fraction,
                        height = 3.dp,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ep.title,
                    fontFamily = KurumiDisplay,
                    fontSize = 13.sp,
                    color = KurumiText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                OsdText(epLabel)
                ep.overview?.let { ov ->
                    Text(
                        text = ov,
                        style = MaterialTheme.typography.labelSmall,
                        color = KurumiTextDim,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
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
                PixelIcon(
                    painter = painterResource(Res.drawable.px_check),
                    contentDescription = if (completed) "Watched" else "Mark watched",
                    modifier = Modifier
                        .size(28.dp)
                        .alpha(if (completed) 1f else 0.4f),
                )
            }
        }
    }
}
