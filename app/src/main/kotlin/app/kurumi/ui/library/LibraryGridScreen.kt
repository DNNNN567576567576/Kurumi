package app.kurumi.ui.library

import app.kurumi.ui.res.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.lists.Shelf
import app.kurumi.R
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.LibrarySortOption
import app.kurumi.core.ui.LibraryUiState
import app.kurumi.core.ui.LibraryError
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlitchTitle
import app.kurumi.ui.theme.rememberReducedMotion
import app.kurumi.ui.theme.KurumiPanel
import app.kurumi.ui.theme.navBarInset
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.glass

@Composable
fun LibraryGridScreen(
    vm: LibraryViewModel,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
) {
    var shelf by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Shelf?>(null) }
    val state by vm.state.collectAsStateWithLifecycle()
    // ids that already ran their entrance; saveable so coming back from Details doesn't replay it
    val seen = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<MutableSet<String>, String>(save = { it.toList() }, restore = { it.toMutableSet() }),
    ) { mutableSetOf<String>() }
    AnimatedContent(
        targetState = shelf,
        transitionSpec = { fadeIn(tween(180, delayMillis = 90)) togetherWith fadeOut(tween(90)) },
        label = "shelf",
    ) { activeShelf ->
        if (activeShelf != null) {
            androidx.activity.compose.BackHandler { shelf = null }
            val driveItems = remember(state.allItems) { state.allItems.map { it.item } }
            CollectionsScreen(activeShelf, { shelf = it }, driveItems, onOpenDetails)
        } else {
            LibraryHome(vm, state, seen, onOpenDetails, onPlay, onOpenSettings, onSignOut) { shelf = it }
        }
    }
}

@Composable
private fun LibraryHome(
    vm: LibraryViewModel,
    state: LibraryUiState,
    seen: MutableSet<String>,
    onOpenDetails: (itemId: String) -> Unit,
    onPlay: (fileId: String, title: String) -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    onShelf: (Shelf?) -> Unit,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(state.searchQuery.isNotEmpty()) }
    val searchFocus = remember { FocusRequester() }
    val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error

    LaunchedEffect(searchOpen) {
        if (searchOpen) runCatching { searchFocus.requestFocus() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        // one scroll: header, continue row, tabs and grid are all items of the same grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 118.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp + navBarInset()),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (searchOpen) {
                        TextField(
                            value = state.searchQuery,
                            onValueChange = vm::updateSearchQuery,
                            placeholder = { Text("Search title, genre, cast", color = KurumiTextDim) },
                            singleLine = true,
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
                            modifier = Modifier
                                .weight(1f)
                                .glass()
                                .focusRequester(searchFocus),
                        )
                        Spacer(Modifier.size(10.dp))
                        GlassCircle(size = 40.dp, onClick = {
                            vm.updateSearchQuery("")
                            searchOpen = false
                        }) {
                            PixelIcon(
                                painter = painterResource(Res.drawable.px_close),
                                contentDescription = "Close search",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            GlitchTitle("Kurumi", MaterialTheme.typography.headlineMedium, KurumiText)
                            Text(
                                "  ${state.items.size}",
                                style = MaterialTheme.typography.titleMedium,
                                color = KurumiTextDim,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                        androidx.compose.material3.IconButton(onClick = { searchOpen = true }) {
                            PixelIcon(painterResource(Res.drawable.px_search), "Search", Modifier.size(22.dp))
                        }
                        Box {
                            androidx.compose.material3.IconButton(onClick = { showSortMenu = true }) {
                                PixelIcon(painterResource(Res.drawable.px_sort_vertical), "Filter and sort", Modifier.size(22.dp),
                                    tint = if (state.selectedTypeFilter != null) KurumiRed else KurumiText)
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false },
                                containerColor = KurumiPanel, shape = RoundedCornerShape(3.dp)) {
                                (listOf(null) + listOf(MediaType.MOVIE, MediaType.TV_SHOW)).forEach { type ->
                                    DropdownMenuItem(text = { Text(type?.displayName ?: "All titles",
                                        color = if (type == state.selectedTypeFilter) KurumiRed else KurumiText) },
                                        onClick = { vm.selectTypeFilter(type); showSortMenu = false })
                                }
                                androidx.compose.material3.HorizontalDivider()
                                LibrarySortOption.entries.forEach { option ->
                                    DropdownMenuItem(text = { Text(option.label,
                                        color = if (option == state.sortOption) KurumiRed else KurumiText) },
                                        onClick = { vm.selectSortOption(option); showSortMenu = false })
                                }
                                androidx.compose.material3.HorizontalDivider()
                                DropdownMenuItem(text = { Text("Refresh library") }, enabled = canScan,
                                    onClick = { showSortMenu = false; vm.syncIncremental() })
                            }
                        }

                        Spacer(Modifier.size(4.dp))
                        val reduced = rememberReducedMotion()
                        var cogTurns by remember { mutableIntStateOf(0) }
                        val cogAngle by animateFloatAsState(
                            cogTurns * 90f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "cog",
                        )
                        GlassCircle(size = 40.dp, onClick = { cogTurns++; onOpenSettings() }) {
                            Image(
                                imageResource(Res.drawable.nav_settings),
                                contentDescription = "Settings",
                                modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = if (reduced) 0f else cogAngle },
                                filterQuality = FilterQuality.None,
                            )
                        }
                    }
                }
            }

            if (!searchOpen && state.continueWatching.isNotEmpty()) {
                item(key = "continue", span = { GridItemSpan(maxLineSpan) }) {
                    ContinueWatchingRow(
                        seen = seen,
                        entries = state.continueWatching.take(3), // repository sorts most-recently-watched first
                        onPlay = { cw -> onPlay(cw.playFileId, cw.playTitle) },
                        onOpenDetails = { cw -> onOpenDetails(cw.item.id) },
                        onRemove = vm::removeFromContinueWatching,
                    )
                }
            }

            item(key = "tabs", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    LibraryTabs(null, state.allItems.size, horizontalInset = 0.dp, onSelect = onShelf)
                    ScanStatusBanner(
                        scanState = state.scanState,
                        onRetry = vm::syncIncremental,
                        horizontalInset = 0.dp,
                    )
                }
            }

            if (state.items.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(320.dp)) {
                        val err = state.error
                        if (err != null && state.allItems.isEmpty()) {
                            val auth = err is LibraryError.AuthRequired
                            EmptyLibraryState(
                                title = if (auth) "Signed out" else "Can't reach your Drive",
                                subtitle = if (auth) "Your Google session expired." else (err as LibraryError.Other).message,
                                primaryAction = "Try again" to vm::refresh,
                                secondaryAction = if (auth) "Sign in again" to onSignOut else null,
                            )
                        } else EmptyLibraryState(
                            title = "Nothing here",
                            subtitle = "Try a different search or type.",
                            primaryAction = "Reset" to {
                                vm.updateSearchQuery("")
                                vm.selectTypeFilter(null)
                            },
                        )
                    }
                }
            } else {
                itemsIndexed(state.items.distinctBy { it.item.id }, key = { _, it -> it.item.id }) { index, entry ->
                    val fid = entry.item.driveFileId
                    val prog = if (fid != null) state.progressByFileId[fid]?.fraction ?: 0f else 0f
                    PosterCard(
                        entry = entry,
                        progressFraction = prog,
                        modifier = Modifier.fillMaxWidth().animateItem(),
                        seen = seen,
                        index = index,
                        onClick = { onOpenDetails(entry.item.id) },
                    )
                }
            }
        }
    }
}
