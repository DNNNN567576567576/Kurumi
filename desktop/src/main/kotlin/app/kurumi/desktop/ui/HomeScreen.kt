package app.kurumi.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.Shelf
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.LibraryError
import app.kurumi.core.ui.LibrarySortOption
import app.kurumi.desktop.AppGraph
import app.kurumi.desktop.player.PlayRequest
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.library.ContinueWatchingRow
import app.kurumi.ui.library.PosterCard
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.nav_settings
import app.kurumi.ui.res.px_close
import app.kurumi.ui.res.px_search
import app.kurumi.ui.res.px_sort_vertical
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlitchTitle
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiPanel
import app.kurumi.ui.theme.KurumiError
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.glass
import app.kurumi.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource

/** Poster tabs shared by Home and the shelves screen: On Drive / Watchlist / Liked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryTabs(graph: AppGraph, selected: Shelf?, driveCount: Int, onSelect: (Shelf?) -> Unit) {
    val titles by graph.lists.titles.collectAsState()
    val tabs = listOf(null to "On Drive", Shelf.WANT to "Watchlist", Shelf.LIKED to "Liked")
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEach { (shelf, label) ->
            val count = if (shelf == null) driveCount else titles.count { it.shelf == shelf }
            KurumiChip("$label $count", selected == shelf, { onSelect(shelf) }, Modifier.focusRing(RoundedCornerShape(2.dp)).handCursor())
        }
    }
}

@Composable
private fun LibraryErrorCard(error: LibraryError, onRetry: () -> Unit, onSignIn: () -> Unit) {
    val auth = error is LibraryError.AuthRequired
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).glass().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OsdText(if (auth) "SIGNED OUT" else "CAN'T REACH YOUR DRIVE", KurumiError)
            Text(
                if (auth) "Your Google session expired. Sign in again to load your library."
                else (error as LibraryError.Other).message,
                style = MaterialTheme.typography.bodyMedium, color = KurumiText, textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VcrKey("Try again", onRetry, Modifier.focusRing().handCursor())
                if (auth) VcrKey("Sign in again", onSignIn, Modifier.focusRing().handCursor(), primary = false)
            }
        }
    }
}

/** First playable file for a library entry: the movie file, or a series' in-progress / next-unwatched episode. */
fun playTargetFor(entry: MediaItemWithSeasons, progress: Map<String, WatchProgress>): PlayRequest? {
    val item = entry.item
    if (!item.isSeries) {
        val fid = item.driveFileId ?: return null
        return PlayRequest(item.id, fid, item.title)
    }
    val eps = entry.allEpisodes
    val ep = eps.filter { progress[it.driveFileId]?.let { p -> !p.completed && p.positionMs > 10_000 } == true }
        .maxByOrNull { progress.getValue(it.driveFileId).updatedAt }
        ?: eps.firstOrNull { progress[it.driveFileId]?.completed != true }
        ?: eps.firstOrNull() ?: return null
    return PlayRequest(
        item.id, ep.driveFileId,
        "%s · S%02dE%02d · %s".format(item.title, ep.seasonNumber, ep.episodeNumber, ep.title),
        "S${ep.seasonNumber}E${ep.episodeNumber}",
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    graph: AppGraph,
    nav: Navigator,
    gridState: LazyGridState,
    seen: MutableSet<String>,
) {
    val vm = graph.libraryVm
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    var showSortMenu by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error

    LaunchedEffect(nav.searchSignal) {
        if (nav.searchSignal > 0) runCatching { searchFocus.requestFocus() }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 170.dp),
            contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
            modifier = Modifier.fillMaxHeight().widthIn(max = 1600.dp).fillMaxWidth(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                        GlitchTitle("Kurumi", MaterialTheme.typography.headlineLarge, KurumiText)
                        Text(
                            "  ${state.items.size}", style = MaterialTheme.typography.titleMedium, color = KurumiTextDim,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    TextField(
                        value = state.searchQuery,
                        onValueChange = vm::updateSearchQuery,
                        placeholder = { Text("Search title, genre, cast   (Ctrl+F)", color = KurumiTextDim) },
                        singleLine = true,
                        leadingIcon = { PixelIcon(painterResource(Res.drawable.px_search), null, Modifier.size(20.dp)) },
                        trailingIcon = if (state.searchQuery.isNotEmpty()) ({
                            IconButton(onClick = { vm.updateSearchQuery("") }) {
                                PixelIcon(painterResource(Res.drawable.px_close), "Clear search", Modifier.size(18.dp))
                            }
                        }) else null,
                        shape = RoundedCornerShape(3.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = KurumiText,
                            unfocusedTextColor = KurumiText,
                            cursorColor = KurumiRed,
                        ),
                        modifier = Modifier.width(380.dp).glass().focusRequester(searchFocus).focusRing(),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box {
                        IconButton(onClick = { showSortMenu = true }, modifier = Modifier.handCursor()) {
                            PixelIcon(
                                painterResource(Res.drawable.px_sort_vertical), "Filter and sort", Modifier.size(22.dp),
                                tint = if (state.selectedTypeFilter != null) KurumiRed else KurumiText,
                            )
                        }
                        DropdownMenu(showSortMenu, { showSortMenu = false }, containerColor = KurumiPanel, shape = RoundedCornerShape(3.dp)) {
                            (listOf(null) + listOf(MediaType.MOVIE, MediaType.TV_SHOW)).forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type?.displayName ?: "All titles", color = if (type == state.selectedTypeFilter) KurumiRed else KurumiText) },
                                    onClick = { vm.selectTypeFilter(type); showSortMenu = false },
                                )
                            }
                            HorizontalDivider()
                            LibrarySortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label, color = if (option == state.sortOption) KurumiRed else KurumiText) },
                                    onClick = { vm.selectSortOption(option); showSortMenu = false },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Refresh library") }, enabled = canScan,
                                onClick = { showSortMenu = false; vm.syncIncremental() },
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    val reduced = rememberReducedMotion()
                    var cogTurns by remember { mutableIntStateOf(0) }
                    val cogAngle by animateFloatAsState(cogTurns * 90f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "cog")
                    GlassCircle(size = 40.dp, onClick = { cogTurns++; nav.push(Screen.Settings) }, modifier = Modifier.focusRing().handCursor()) {
                        Image(
                            imageResource(Res.drawable.nav_settings), "Settings",
                            Modifier.size(26.dp).graphicsLayer { rotationZ = if (reduced) 0f else cogAngle },
                            filterQuality = FilterQuality.None,
                        )
                    }
                }
            }

            item(key = "downloads", span = { GridItemSpan(maxLineSpan) }) { DownloadProgressPanel(graph, nav) }
            if (state.searchQuery.isEmpty() && state.continueWatching.isNotEmpty()) {
                item(key = "continue", span = { GridItemSpan(maxLineSpan) }) {
                    ContinueWatchingRow(
                        seen = seen,
                        entries = state.continueWatching.take(3),
                        onPlay = { cw -> nav.push(Screen.Player(PlayRequest(cw.item.id, cw.playFileId, cw.playTitle,
                            cw.episode?.let { "S${it.seasonNumber}E${it.episodeNumber}" }))) },
                        onOpenDetails = { cw -> nav.push(Screen.Details(cw.item.id)) },
                        onRemove = vm::removeFromContinueWatching,
                    )
                }
            }

            item(key = "tabs", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    LibraryTabs(graph, null, state.allItems.size, nav::selectShelf)
                    ScanStatusBanner(state.scanState, onRetry = vm::syncIncremental)
                }
            }

            if (state.items.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(320.dp)) {
                        val err = state.error
                        if (err != null && state.allItems.isEmpty()) {
                            LibraryErrorCard(err, onRetry = vm::refresh, onSignIn = graph.auth::signOut)
                        } else if (state.allItems.isEmpty() && !state.initialLoadComplete) {
                            EmptyState("Loading your library…", "", loading = true)
                        } else if (state.allItems.isEmpty()) {
                            EmptyState(
                                "Your library is empty",
                                "Add a Drive folder in Settings, then run a sync.",
                                primaryAction = "Open settings" to { nav.push(Screen.Settings) },
                            )
                        } else {
                            EmptyState(
                                "Nothing here", "Try a different search or type.",
                                primaryAction = "Reset" to { vm.updateSearchQuery(""); vm.selectTypeFilter(null) },
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(state.items.distinctBy { it.item.id }, key = { _, it -> it.item.id }) { index, entry ->
                    val fid = entry.item.driveFileId
                    val prog = if (fid != null) state.progressByFileId[fid]?.fraction ?: 0f else 0f
                    PosterContextMenu(graph, entry, state.progressByFileId, nav, scope) {
                        PosterCard(
                            entry = entry,
                            progressFraction = prog,
                            modifier = Modifier.fillMaxWidth().animateItem().posterHover(),
                            seen = seen,
                            index = index,
                            onClick = { nav.push(Screen.Details(entry.item.id)) },
                        )
                    }
                }
            }
        }
        VerticalScrollbar(
            rememberScrollbarAdapter(gridState),
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterContextMenu(
    graph: AppGraph,
    entry: MediaItemWithSeasons,
    progress: Map<String, WatchProgress>,
    nav: Navigator,
    scope: kotlinx.coroutines.CoroutineScope,
    content: @Composable () -> Unit,
) {
    val item = entry.item
    fun save(shelf: Shelf) = graph.lists.save(
        SavedTitle(
            title = item.title, shelf = shelf, year = item.year, driveItemId = item.id,
            posterUrl = item.posterUrl, imdbRating = item.rating, isSeries = item.isSeries,
        ),
    )
    ContextMenuArea(items = {
        buildList {
            playTargetFor(entry, progress)?.let { add(ContextMenuItem("Play") { nav.push(Screen.Player(it)) }) }
            add(ContextMenuItem("Details") { nav.push(Screen.Details(item.id)) })
            add(ContextMenuItem("Add to Watchlist") { save(Shelf.WANT) })
            add(ContextMenuItem("Like") { save(Shelf.LIKED) })
            add(ContextMenuItem("Mark watched") { scope.launch { graph.repository.setItemWatched(item.id, true) } })
        }
    }, content = content)
}
