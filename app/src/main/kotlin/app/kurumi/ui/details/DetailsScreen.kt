package app.kurumi.ui.details

import androidx.compose.ui.draw.alpha

import app.kurumi.ui.PixelIcon

import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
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
import app.kurumi.ui.library.PosterThumbnail
import app.kurumi.ui.library.SmallBadge
import app.kurumi.ui.library.formatSize
import app.kurumi.ui.theme.sharedPoster
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.GradientProgress
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiEdgeSoft
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.fadeIntoAurora
import app.kurumi.ui.theme.navBarClearance
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.SectionTitle
import app.kurumi.ui.theme.glass
import coil.compose.AsyncImage
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import app.kurumi.ui.theme.KurumiOnAccent
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

            val context = LocalContext.current
            var swatchColor by remember(item.id) { mutableStateOf<Color?>(null) }
            val artUrl = item.posterUrl ?: item.backdropUrl
            LaunchedEffect(artUrl) {
                if (artUrl == null) return@LaunchedEffect
                runCatching {
                    val req = ImageRequest.Builder(context).data(artUrl).allowHardware(false).size(128).build()
                    val bmp = (context.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap
                        ?: return@runCatching
                    val sw = withContext(Dispatchers.Default) {
                        Palette.from(bmp).generate().let { it.vibrantSwatch ?: it.lightVibrantSwatch ?: it.dominantSwatch }
                    }
                    if (sw != null) swatchColor = lerp(Color(sw.rgb), KurumiRed, 0.35f)
                }
            }
            val tint by animateColorAsState(swatchColor ?: KurumiRed, tween(600), label = "tint")
            val glowAlpha by animateFloatAsState(if (swatchColor == null) 0f else 1f, tween(600), label = "glow")

            LazyColumn(
                contentPadding = PaddingValues(bottom = 48.dp + navBarClearance()),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Hero Backdrop + Poster Header
                item(key = "header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                // not clipped by the Box, so it scrolls away with the header
                                drawRect(
                                    brush = Brush.radialGradient(
                                        listOf(tint.copy(alpha = 0.55f * glowAlpha), Color.Transparent),
                                        center = Offset(size.width / 2f, 120.dp.toPx()),
                                        radius = size.width,
                                    ),
                                    size = Size(size.width, 520.dp.toPx()),
                                )
                            },
                    ) {
                        val backdrop = item.backdropUrl ?: item.posterUrl
                        if (backdrop != null) {
                            AsyncImage(
                                model = backdrop,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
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
                                        // back to clear so the tint doesn't end in a hard line below the header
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
                            PosterThumbnail(
                                posterUrl = item.posterUrl,
                                isSeries = item.isSeries,
                                modifier = Modifier
                                    .size(width = 112.dp, height = 168.dp)
                                    .sharedPoster(item.id)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, KurumiEdgeSoft, RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    fontSize = 30.sp,
                                    fontFamily = app.kurumi.ui.theme.DisplayFont,
                                    lineHeight = 34.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KurumiText,
                                )
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    GlassBadge(modifier = Modifier.border(1.dp, tint.copy(alpha = 0.45f * glowAlpha), RoundedCornerShape(999.dp))) {
                                        Text(item.type.displayName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = KurumiRed)
                                    }
                                    item.year?.let { GlassBadge { Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
                                    item.runtimeMinutes?.let { GlassBadge { Text("${it}m", style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
                                    item.resolution?.uppercase()?.let { GlassBadge { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
                                    item.rating?.let { rating ->
                                        GlassBadge {
                                            PixelIcon(
                                                painter = painterResource(R.drawable.px_star),
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "%.1f".format(Locale.US, rating),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = KurumiText,
                                            )
                                        }
                                    }
                                }
                                if (item.genres.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = item.genres.joinToString(" · "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KurumiTextDim,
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
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (playTarget != null) {
                            TintedPlayButton(
                                text = playTarget.buttonLabel,
                                tint = tint,
                                onClick = { onPlay(playTarget.driveFileId, playTarget.displayTitle) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (playTarget.progressFraction > 0.02f) {
                                GradientProgress(
                                    fraction = playTarget.progressFraction,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        app.kurumi.ui.library.TitleListActions(item)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            GlassPill(
                                onClick = vm::toggleItemWatched,
                                modifier = Modifier.weight(1f),
                            ) {
                                Spacer(Modifier.weight(1f))
                                PixelIcon(
                                    painter = painterResource(if (state.isAllWatched) R.drawable.px_check else R.drawable.px_plus),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (state.isAllWatched) "Watched" else "Mark watched",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KurumiText,
                                )
                                Spacer(Modifier.weight(1f))
                            }

                            GlassPill(
                                onClick = vm::openFixMatch,
                                modifier = Modifier.weight(1f),
                            ) {
                                Spacer(Modifier.weight(1f))
                                PixelIcon(
                                    painter = painterResource(R.drawable.px_settings_cog),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Fix match",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KurumiText,
                                )
                                Spacer(Modifier.weight(1f))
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
                            color = KurumiTextDim,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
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
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SectionTitle("Episodes (${entry.episodeCount})", modifier = Modifier.padding(horizontal = 20.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(entry.seasons, key = { it.seasonNumber }) { season ->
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
                        painter = painterResource(R.drawable.px_arrow_left),
                        contentDescription = "Back",
                        modifier = Modifier.size(22.dp),
                    )
                }
                GlassCircle(size = 40.dp, onClick = vm::openFixMatch) {
                    PixelIcon(
                        painter = painterResource(R.drawable.px_settings_cog),
                        contentDescription = "Fix match",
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
                .border(1.dp, KurumiEdge, CircleShape),
        ) {
            if (member.photoUrl != null) {
                AsyncImage(
                    model = member.photoUrl,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                PixelIcon(
                    painter = painterResource(R.drawable.px_user),
                    contentDescription = null,
                    tint = KurumiTextDim,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = member.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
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

    val cardShape = RoundedCornerShape(14.dp)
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(KurumiBg),
            ) {
                if (ep.stillUrl != null) {
                    AsyncImage(
                        model = ep.stillUrl,
                        contentDescription = ep.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                GlassBadge(modifier = Modifier.align(Alignment.TopStart).padding(4.dp)) {
                    Text(
                        text = epLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = KurumiText,
                    )
                }
                PixelIcon(
                    painter = painterResource(R.drawable.px_play),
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
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = KurumiText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                    painter = painterResource(R.drawable.px_check),
                    contentDescription = if (completed) "Watched" else "Mark watched",
                    modifier = Modifier
                        .size(28.dp)
                        .alpha(if (completed) 1f else 0.4f),
                )
            }
        }
    }
}

/** Play button in the title's own color; lightened when the tint is too dark for the dark label. */
@Composable
private fun TintedPlayButton(text: String, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val base = if (tint.luminance() < 0.3f) lerp(tint, Color.White, 0.35f) else tint
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .shadow(16.dp, shape, spotColor = base, ambientColor = base)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(base, lerp(base, Color(0xFFE78AE0), 0.5f))))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        PixelIcon(
            painter = painterResource(R.drawable.px_play),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = KurumiOnAccent,
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = KurumiOnAccent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
    }
}
