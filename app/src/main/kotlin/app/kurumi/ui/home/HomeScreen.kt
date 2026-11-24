package app.kurumi.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import app.kurumi.ui.theme.KurumiInactive
import app.kurumi.ui.theme.ShimmerImage
import app.kurumi.ui.theme.pressScale
import app.kurumi.ui.theme.sharedPoster
import app.kurumi.ui.theme.shimmer
import kotlinx.coroutines.delay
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
import app.kurumi.ui.theme.KurumiAccentSoft
import app.kurumi.ui.theme.fadeIntoAurora
import app.kurumi.ui.theme.navBarClearance
import androidx.compose.foundation.layout.fillMaxHeight
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.DisplayFont
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.SectionTitle
import app.kurumi.ui.theme.glass
import java.util.Locale

private val HeaderHeight = 62.dp
private val HeroHeight = 480.dp

@Composable
fun HomeScreen(
    vm: LibraryViewModel,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 300 } }
    val belowHeader = Modifier.statusBarsPadding().padding(top = HeaderHeight)

    // Edge-to-edge: the hero draws behind the status bar; the header row floats over it.
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            !state.initialLoadComplete && state.allItems.isEmpty() -> HomeSkeleton()
            state.allItems.isEmpty() && state.scanState is ScanState.Scanning -> {
                val s = state.scanState as ScanState.Scanning
                Box(belowHeader) {
                    EmptyLibraryState(
                        title = "Scanning ${s.sectionName}…",
                        subtitle = "${s.foldersVisited} folders checked · ${s.videosFound} videos found",
                        loading = true,
                    )
                }
            }
            state.allItems.isEmpty() -> {
                Box(belowHeader) {
                    EmptyLibraryState(
                        title = "No media indexed yet",
                        subtitle = "Add movies or shows to your cloud folder, then scan.",
                        primaryAction = "Scan now" to vm::scanAll,
                        secondaryAction = "Browse folders" to onOpenBrowser,
                    )
                }
            }
            else -> HomeContent(
                state = state,
                listState = listState,
                onOpenDetails = onOpenDetails,
                onPlay = onPlay,
                onRemoveContinue = vm::removeFromContinueWatching,
            )
        }

        Column(modifier = Modifier.align(Alignment.TopStart)) {
            val headerBg by animateColorAsState(if (scrolled) KurumiBg else Color.Transparent, label = "headerBg")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                KurumiWordmark(26)
                GlassCircle(size = 40.dp, onClick = { if (canScan) vm.syncIncremental() }) {
                    PixelIcon(
                        painter = painterResource(R.drawable.px_reload),
                        contentDescription = "Scan library",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            ScanStatusBanner(
                scanState = state.scanState,
                onRetry = vm::syncIncremental,
            )
        }
    }
}

/** Fades + slides up 16dp, staggered 60ms per [index]; plays once per Home entry (tracked in [revealed]). */
@Composable
private fun Modifier.revealOnce(index: Int, revealed: MutableSet<Int>): Modifier {
    val progress = remember { Animatable(if (index in revealed) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (progress.value >= 1f) return@LaunchedEffect
        revealed += index
        delay(index * 60L)
        progress.animateTo(1f, tween(350))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 16.dp.toPx()
    }
}

@Composable
private fun HomeSkeleton() {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(HeroHeight).shimmer())
        Spacer(Modifier.height(24.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                Box(Modifier.width(130.dp).height(194.dp).clip(RoundedCornerShape(10.dp)).shimmer())
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: LibraryUiState,
    listState: LazyListState,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
    onRemoveContinue: (ContinueWatchingEntry) -> Unit,
) {
    // rows that already faded in; survives items leaving/re-entering the lazy list
    val revealed = remember { mutableSetOf<Int>() }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 32.dp + navBarClearance()),
        verticalArrangement = Arrangement.spacedBy(26.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        val featured = state.featuredItems
        if (featured.isNotEmpty()) {
            item(key = "hero") {
                HeroPager(
                    items = featured,
                    scrollOffset = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f },
                    onPlay = { entry ->
                        val detailsState = DetailsUiState(entry = entry, progressByFileId = state.progressByFileId)
                        detailsState.primaryPlayTarget?.let { onPlay(it.driveFileId, it.displayTitle) }
                    },
                    onDetails = { onOpenDetails(it.item.id) },
                )
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item(key = "row_continue_watching") {
                ContinueWatchingRow(
                    modifier = Modifier.revealOnce(0, revealed),
                    entries = state.continueWatching,
                    onPlay = { cw -> onPlay(cw.playFileId, cw.playTitle) },
                    onOpenDetails = { cw -> onOpenDetails(cw.item.id) },
                    onRemove = onRemoveContinue,
                )
            }
        }

        itemsIndexed(state.homeRows, key = { _, row -> row.id }) { index, row ->
            PosterRowSection(
                modifier = Modifier.revealOnce(index + 1, revealed),
                row = row,
                state = state,
                // same item can sit in several rows; shared-element keys must be unique on screen
                shared = row.id == "recent",
                onOpenDetails = onOpenDetails,
            )
        }
    }
}

@Composable
private fun HeroPager(
    items: List<MediaItemWithSeasons>,
    scrollOffset: () -> Float,
    onPlay: (MediaItemWithSeasons) -> Unit,
    onDetails: (MediaItemWithSeasons) -> Unit,
) {
    val pagerState = rememberPagerState { items.size }
    val dragged by pagerState.interactionSource.collectIsDraggedAsState()
    // settledPage (not currentPage) so the auto-scroll itself does not cancel this effect mid-animation
    LaunchedEffect(pagerState.settledPage, dragged, items.size) {
        if (dragged || items.size < 2) return@LaunchedEffect
        delay(6_000)
        pagerState.animateScrollToPage((pagerState.settledPage + 1) % items.size)
    }

    Box(modifier = Modifier.fillMaxWidth().height(HeroHeight)) {
        HorizontalPager(state = pagerState, key = { items[it].item.id }, modifier = Modifier.fillMaxSize()) { page ->
            val entry = items[page]
            HeroPage(
                entry = entry,
                pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction,
                scrollOffset = scrollOffset,
                onPlay = { onPlay(entry) },
                onDetails = { onDetails(entry) },
            )
        }
        if (items.size > 1) {
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(items.size) { i ->
                    val active = pagerState.currentPage == i
                    val w by animateDpAsState(if (active) 16.dp else 6.dp, label = "dotW")
                    Box(
                        Modifier
                            .width(w)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) KurumiRed else KurumiInactive.copy(alpha = 0.6f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroPage(
    entry: MediaItemWithSeasons,
    pageOffset: Float,
    scrollOffset: () -> Float,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
) {
    val item = entry.item
    val imageUrl = item.backdropUrl ?: item.posterUrl

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDetails),
    ) {
        if (imageUrl != null) {
            ShimmerImage(
                model = imageUrl,
                contentDescription = item.title,
                modifier = Modifier
                    .fillMaxSize()
                    .fadeIntoAurora()
                    // scaled up so the parallax shift never exposes an edge
                    .graphicsLayer {
                        translationX = pageOffset * 40.dp.toPx()
                        // parallax: image drifts down at 0.5x scroll; capped at the 10% overscan so no edge shows
                        translationY = (scrollOffset() * 0.5f).coerceAtMost(size.height * 0.1f)
                        scaleX = 1.2f
                        scaleY = 1.2f
                    },
            )
        }

        // soft scrim behind the text area only
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.25f to KurumiBg.copy(alpha = 0.7f),
                        1f to KurumiBg.copy(alpha = 0.85f),
                    ),
                ),
        )
        // keeps the status bar and header row readable over bright artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(
                    Brush.verticalGradient(
                        0f to KurumiBg.copy(alpha = 0.85f),
                        0.55f to KurumiBg.copy(alpha = 0.5f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 36.dp),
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
                        color = KurumiAccentSoft,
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
                fontSize = 30.sp,
                fontFamily = DisplayFont,
                lineHeight = 36.sp,
                fontWeight = FontWeight.SemiBold,
                color = KurumiText,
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
                GradientButton(text = "Play", onClick = onPlay, icon = R.drawable.px_play, glow = true)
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
    modifier: Modifier = Modifier,
    entries: List<ContinueWatchingEntry>,
    onPlay: (ContinueWatchingEntry) -> Unit,
    onOpenDetails: (ContinueWatchingEntry) -> Unit,
    onRemove: (ContinueWatchingEntry) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Continue watching", Modifier.padding(horizontal = 16.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(entries, key = { "${it.item.id}:${it.playFileId}" }) { cw ->
                ContinueWatchingCard(
                    entry = cw,
                    onPlay = { onPlay(cw) },
                    onOpenDetails = { onOpenDetails(cw) },
                    onRemove = { onRemove(cw) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingCard(
    entry: ContinueWatchingEntry,
    onPlay: () -> Unit,
    onOpenDetails: () -> Unit,
    onRemove: () -> Unit,
) {
    val thumbUrl = entry.episode?.stillUrl ?: entry.item.backdropUrl ?: entry.item.posterUrl
    val shape = RoundedCornerShape(18.dp)
    val leftMs = (entry.progress.durationMs - entry.progress.positionMs).coerceAtLeast(0L)
    val leftMin = (leftMs / 60_000L).toInt()
    val left = if (entry.progress.durationMs <= 0L) null else if (leftMin >= 60) "${leftMin / 60}h ${leftMin % 60}m left" else "$leftMin min left"
    val meta = listOfNotNull(
        entry.episode?.let { "S${it.seasonNumber}" },
        entry.episode?.let { "E${it.episodeNumber}" },
        left,
    ).joinToString(" · ").ifBlank { entry.item.year?.toString().orEmpty() }

    val source = remember { MutableInteractionSource() }
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .pressScale(source)
            .width(250.dp)
            .height(150.dp)
            .clip(shape)
            .background(KurumiSurface)
            .border(1.dp, KurumiEdge, shape)
            .combinedClickable(interactionSource = source, indication = LocalIndication.current, onClick = onPlay, onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menu = true
            }),
    ) {
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Details") }, onClick = { menu = false; onOpenDetails() })
            DropdownMenuItem(text = { Text("Remove from Continue watching") }, onClick = { menu = false; onRemove() })
        }
        if (thumbUrl != null) {
            ShimmerImage(
                model = thumbUrl,
                contentDescription = entry.item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        val panelShape = RoundedCornerShape(14.dp)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(8.dp)
                .clip(panelShape)
                .background(Color(0xFF140A23).copy(alpha = 0.86f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), panelShape)
                .padding(10.dp),
        ) {
            Text(
                text = entry.item.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = KurumiText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    fontSize = 13.sp,
                    color = KurumiText.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            GradientProgress(
                fraction = entry.progress.fraction,
                fill = KurumiAccentSoft,
                track = Color.White.copy(alpha = 0.18f),
            )
        }
    }
}

@Composable
private fun PosterRowSection(
    modifier: Modifier = Modifier,
    row: HomeRow,
    state: LibraryUiState,
    shared: Boolean,
    onOpenDetails: (itemId: String) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    sharedElement = shared,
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
    sharedElement: Boolean = true,
    onClick: () -> Unit,
) {
    val item = entry.item
    val shape = RoundedCornerShape(14.dp)
    val source = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(130.dp)
            .pressScale(source)
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(if (sharedElement) Modifier.sharedPoster(item.id) else Modifier)
                .clip(shape)
                .background(KurumiSurface)
                .border(1.dp, KurumiEdgeSoft, shape),
        ) {
            if (item.posterUrl != null) {
                ShimmerImage(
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
