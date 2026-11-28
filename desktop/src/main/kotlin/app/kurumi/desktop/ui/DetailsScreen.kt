package app.kurumi.desktop.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.visibleShelves
import app.kurumi.core.model.CastMember
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.ui.DetailsUiState
import app.kurumi.core.ui.DetailsViewModel
import app.kurumi.desktop.AppGraph
import app.kurumi.desktop.player.PlayRequest
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_arrow_left
import app.kurumi.ui.res.px_check
import app.kurumi.ui.res.px_play
import app.kurumi.ui.res.px_plus
import app.kurumi.ui.res.px_settings_cog
import app.kurumi.ui.res.px_tv
import app.kurumi.ui.res.px_user
import app.kurumi.ui.res.px_video
import app.kurumi.ui.theme.ClockDial
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GradientProgress
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiDisplay
import app.kurumi.ui.theme.KurumiDuotone
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.KurumiViolet
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.SealStamp
import app.kurumi.ui.theme.SectionTitle
import app.kurumi.ui.theme.ShimmerImage
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.VhsBox
import app.kurumi.ui.theme.catalogNo
import app.kurumi.ui.theme.fadeIntoAurora
import app.kurumi.ui.theme.glass
import app.kurumi.ui.theme.spineColorFor
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.painterResource
import java.util.Locale

private val WIDE_BREAKPOINT = 1100.dp

@Composable
fun DetailsScreen(graph: AppGraph, nav: Navigator, itemId: String) {
    val vm = rememberVm(itemId) { graph.newDetails(itemId) }
    val state by vm.state.collectAsState()
    val fixMatch by vm.fixMatchState.collectAsState()
    val entry = state.entry

    Box(Modifier.fillMaxSize()) {
        if (entry == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = KurumiRed) }
        } else {
            val item = entry.item
            val backdrop = item.backdropUrl ?: item.posterUrl
            if (backdrop != null) {
                AsyncImage(
                    backdrop, null, Modifier.fillMaxWidth().height(520.dp).alpha(0.55f).fadeIntoAurora(),
                    contentScale = ContentScale.Crop, colorFilter = KurumiDuotone,
                )
            }
            Box(
                Modifier.fillMaxWidth().height(520.dp).background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.5f to KurumiBg.copy(alpha = 0.35f), 1f to KurumiBg.copy(alpha = 0.85f)),
                ),
            )
            BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth >= WIDE_BREAKPOINT) WideLayout(graph, nav, vm, state) else NarrowLayout(graph, nav, vm, state)
            }
        }
        GlassCircle(40.dp, onClick = { nav.pop() }, modifier = Modifier.padding(start = 24.dp, top = 20.dp).focusRing().handCursor()) {
            PixelIcon(painterResource(Res.drawable.px_arrow_left), "Back", Modifier.size(22.dp))
        }
    }

    fixMatch?.let { fix ->
        FixMatchDialog(
            state = fix, onQueryChange = vm::updateFixMatchQuery, onSearch = { vm.searchFixMatch() },
            onSelectCandidate = vm::applyFixMatch, onClearToFilename = vm::clearFixMatchToFilename, onDismiss = vm::closeFixMatch,
        )
    }
}

private fun playRequest(item: MediaItem, fileId: String, title: String, ep: EpisodeItem? = null) =
    PlayRequest(item.id, fileId, title, ep?.let { "S${it.seasonNumber}E${it.episodeNumber}" })

@Composable
private fun WideLayout(graph: AppGraph, nav: Navigator, vm: DetailsViewModel, state: DetailsUiState) {
    val item = state.entry!!.item
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Row(Modifier.fillMaxHeight().widthIn(max = 1500.dp).fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 76.dp)) {
            Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                PosterBox(item, Modifier.size(width = 300.dp, height = 450.dp))
                ActionKeys(graph, nav, vm, state)
            }
            Spacer(Modifier.width(44.dp))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 56.dp), modifier = Modifier.fillMaxSize()) {
                    item("info") { InfoBlock(item, titleSize = 40.sp) }
                    contentSections(graph, nav, vm, state, horizontalPad = 0.dp)
                }
                VerticalScrollbar(rememberScrollbarAdapter(listState), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun NarrowLayout(graph: AppGraph, nav: Navigator, vm: DetailsViewModel, state: DetailsUiState) {
    val item = state.entry!!.item
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 76.dp, bottom = 56.dp), modifier = Modifier.fillMaxSize()) {
            item("header") {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                    PosterBox(item, Modifier.size(width = 150.dp, height = 225.dp))
                    Spacer(Modifier.width(24.dp))
                    Box(Modifier.weight(1f)) { InfoBlock(item, titleSize = 30.sp) }
                }
            }
            item("actions") { Box(Modifier.widthIn(max = 520.dp).padding(bottom = 12.dp)) { ActionKeys(graph, nav, vm, state) } }
            contentSections(graph, nav, vm, state, horizontalPad = 0.dp)
        }
        VerticalScrollbar(rememberScrollbarAdapter(listState), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun PosterBox(item: MediaItem, modifier: Modifier) {
    VhsBox(modifier, spineColorFor(item.id), spineText = catalogNo(item.id)) {
        if (item.posterUrl != null) ShimmerImage(item.posterUrl, item.title, Modifier.fillMaxSize())
        else PixelIcon(painterResource(if (item.isSeries) Res.drawable.px_tv else Res.drawable.px_video), null, Modifier.align(Alignment.Center).size(40.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoBlock(item: MediaItem, titleSize: androidx.compose.ui.unit.TextUnit) {
    Column(Modifier.padding(bottom = 20.dp)) {
        Text(
            item.title, style = MaterialTheme.typography.headlineMedium, fontSize = titleSize, lineHeight = titleSize * 1.2f, color = KurumiText,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassBadge { Text(item.type.displayName.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = KurumiRed) }
            item.year?.let { GlassBadge { Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
            item.runtimeMinutes?.let { GlassBadge { Text("${it}M", style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
            item.resolution?.uppercase(Locale.US)?.let { GlassBadge { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiText) } }
            item.rating?.let { SealStamp(String.format(Locale.US, "%.1f", it), 40.dp) }
        }
        if (item.genres.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            OsdText(item.genres.joinToString(" · ").uppercase(Locale.US), KurumiTextDim)
        }
    }
}

/** Play / list / IMDb / watched / fix-match keys, stacked. */
@Composable
private fun ActionKeys(graph: AppGraph, nav: Navigator, vm: DetailsViewModel, state: DetailsUiState) {
    val item = state.entry!!.item
    val playTarget = state.primaryPlayTarget
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (playTarget != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ep = state.entry!!.allEpisodes.firstOrNull { it.driveFileId == playTarget.driveFileId }
                VcrKey(
                    "▶ ${playTarget.buttonLabel}",
                    onClick = { nav.push(Screen.Player(playRequest(item, playTarget.driveFileId, playTarget.displayTitle, ep))) },
                    modifier = Modifier.weight(1f).focusRing().handCursor(),
                )
                if (playTarget.progressFraction > 0.02f) {
                    Spacer(Modifier.width(10.dp))
                    ClockDial(playTarget.progressFraction, 34.dp)
                }
            }
        }
        TitleListActions(graph, nav, item)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VcrKey(
                if (state.isAllWatched) "Watched" else "Mark watched", vm::toggleItemWatched, Modifier.weight(1f).focusRing().handCursor(),
                painterResource(if (state.isAllWatched) Res.drawable.px_check else Res.drawable.px_plus), primary = false,
            )
            VcrKey("Fix match", vm::openFixMatch, Modifier.weight(1f).focusRing().handCursor(), painterResource(Res.drawable.px_settings_cog), primary = false)
        }
    }
}

/** Add-to-list menu + IMDb key (port of the phone's TitleListActions). */
@Composable
private fun TitleListActions(graph: AppGraph, nav: Navigator, item: MediaItem) {
    val titles by graph.lists.titles.collectAsState()
    val saved = titles.firstOrNull { it.driveItemId == item.id }
        ?: titles.singleOrNull { it.driveItemId == null && it.title.equals(item.title, true) && (it.year == null || it.year == item.year) }
    val entry = saved ?: SavedTitle(title = item.title, year = item.year)
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) {
            VcrKey(
                saved?.shelf?.label ?: "Add to list", { menu = true }, Modifier.fillMaxWidth().focusRing().handCursor(),
                painterResource(if (saved != null) Res.drawable.px_check else Res.drawable.px_plus), primary = false,
            )
            DropdownMenu(menu, { menu = false }) {
                visibleShelves.forEach { shelf ->
                    DropdownMenuItem(text = { Text(shelf.label) }, onClick = {
                        graph.lists.save(entry.copy(shelf = shelf, driveItemId = item.id, posterUrl = entry.posterUrl ?: item.posterUrl, isSeries = item.isSeries))
                        menu = false
                    })
                }
            }
        }
        Box(Modifier.weight(1f)) {
            VcrKey(
                "IMDb", { nav.push(Screen.Imdb(entry.copy(driveItemId = item.id, isSeries = item.isSeries))) },
                Modifier.fillMaxWidth().focusRing().handCursor(), primary = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.contentSections(graph: AppGraph, nav: Navigator, vm: DetailsViewModel, state: DetailsUiState, horizontalPad: Dp) {
    val entry = state.entry ?: return
    val item = entry.item
    item.overview?.let { overview ->
        item("overview") {
            Column(Modifier.padding(vertical = 8.dp).widthIn(max = 900.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Story")
                Text(overview, style = MaterialTheme.typography.bodyLarge, color = KurumiText.copy(alpha = 0.88f))
            }
        }
    }
    if (item.cast.isNotEmpty()) {
        item("cast") {
            Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Cast")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item.cast.take(16).forEach { CastCard(it) }
                }
            }
        }
    }
    if (item.isSeries && entry.seasons.isNotEmpty()) {
        item("seasons") {
            Column(Modifier.padding(top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Episodes (${entry.episodeCount})")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    entry.seasons.forEach { season ->
                        KurumiChip(
                            "${season.name} (${season.episodes.size})", state.selectedSeason?.seasonNumber == season.seasonNumber,
                            { vm.selectSeason(season.seasonNumber) }, Modifier.focusRing(RoundedCornerShape(2.dp)).handCursor(),
                        )
                    }
                }
            }
        }
        items(state.selectedSeason?.episodes.orEmpty().distinctBy { it.driveFileId }, key = { it.driveFileId }) { ep ->
            EpisodeCard(
                ep, state.progressByFileId[ep.driveFileId],
                onPlay = { nav.push(Screen.Player(playRequest(item, ep.driveFileId, DetailsUiState.formatEpisodeDisplayTitle(item.title, ep), ep))) },
                onToggleWatched = { vm.toggleEpisodeWatched(ep) },
            )
        }
    }
}

@Composable
private fun CastCard(member: CastMember) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(KurumiSurface).border(2.dp, KurumiViolet, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (member.photoUrl != null) {
                AsyncImage(
                    member.photoUrl, member.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    colorFilter = KurumiDuotone, error = painterResource(Res.drawable.px_user),
                )
            } else PixelIcon(painterResource(Res.drawable.px_user), null, Modifier.size(32.dp), tint = KurumiTextDim)
        }
        Spacer(Modifier.height(6.dp))
        Text(member.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = KurumiText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        member.character?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiTextDim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun EpisodeCard(ep: EpisodeItem, progress: WatchProgress?, onPlay: () -> Unit, onToggleWatched: () -> Unit) {
    val epLabel = if (ep.endEpisodeNumber != null) "E%02d-E%02d".format(Locale.US, ep.episodeNumber, ep.endEpisodeNumber)
    else "E%02d".format(Locale.US, ep.episodeNumber)
    val completed = progress?.completed == true
    val fraction = progress?.fraction ?: 0f
    val shape = RoundedCornerShape(2.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).focusRing(shape).glass(shape).handCursor().clickable(onClick = onPlay).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 160.dp, height = 90.dp).clip(RoundedCornerShape(2.dp)).background(KurumiBg)) {
            if (ep.stillUrl != null) AsyncImage(ep.stillUrl, ep.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = KurumiDuotone)
            PixelIcon(painterResource(Res.drawable.px_play), "Play", Modifier.align(Alignment.Center).size(28.dp))
            if (fraction > 0.02f) GradientProgress(fraction, Modifier.align(Alignment.BottomCenter), height = 3.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(ep.title, fontFamily = KurumiDisplay, fontSize = 14.sp, color = KurumiText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            OsdText(epLabel)
            ep.overview?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiTextDim, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.height(6.dp))
            MetaBadgesRow(ep.resolution, ep.releaseGroup, ep.sidecarSubtitles.isNotEmpty(), ep.fileSize?.let(::formatSize))
        }
        IconButton(onClick = onToggleWatched, modifier = Modifier.handCursor()) {
            PixelIcon(
                painterResource(Res.drawable.px_check), if (completed) "Watched" else "Mark watched",
                Modifier.size(28.dp).alpha(if (completed) 1f else 0.4f),
            )
        }
    }
}
