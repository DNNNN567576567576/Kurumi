package app.kurumi.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.R
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.LibrarySortOption
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.home.PosterCard
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.KurumiPanel
import app.kurumi.ui.theme.navBarClearance
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiPanelSolid
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.glass

@Composable
fun LibraryGridScreen(
    vm: LibraryViewModel,
    onOpenDetails: (itemId: String) -> Unit,
) {
    var collectionsOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (collectionsOpen) {
        androidx.activity.compose.BackHandler { collectionsOpen = false }
        CollectionsScreen(onBack = { collectionsOpen = false })
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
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
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searchOpen) {
                    TextField(
                        value = state.searchQuery,
                        onValueChange = vm::updateSearchQuery,
                        placeholder = { Text("Search title, genre, cast", color = KurumiTextDim) },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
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
                            .glass(RoundedCornerShape(999.dp))
                            .focusRequester(searchFocus),
                    )
                    Spacer(Modifier.size(10.dp))
                    GlassCircle(size = 40.dp, onClick = {
                        vm.updateSearchQuery("")
                        searchOpen = false
                    }) {
                        PixelIcon(
                            painter = painterResource(R.drawable.px_close),
                            contentDescription = "Close search",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            "Library",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KurumiText,
                        )
                        Text(
                            "  ${state.items.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = KurumiTextDim,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassCircle(size = 40.dp, onClick = { searchOpen = true }) {
                            PixelIcon(
                                painter = painterResource(R.drawable.px_search),
                                contentDescription = "Search",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Box {
                            GlassCircle(size = 40.dp, onClick = { showSortMenu = true }) {
                                PixelIcon(
                                    painter = painterResource(R.drawable.px_sort_vertical),
                                    contentDescription = "Sort library",
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = KurumiPanel,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                LibrarySortOption.entries.forEach { option ->
                                    val selected = state.sortOption == option
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) KurumiRed else KurumiText,
                                            )
                                        },
                                        onClick = {
                                            vm.selectSortOption(option)
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                        GlassCircle(size = 40.dp, onClick = { if (canScan) vm.syncIncremental() }) {
                            PixelIcon(
                                painter = painterResource(R.drawable.px_reload),
                                contentDescription = "Refresh library",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "collections") {
                    KurumiChip(label = "My lists", selected = false, onClick = { collectionsOpen = true })
                }
                item(key = "type_all") {
                    KurumiChip(
                        label = "All",
                        selected = state.selectedTypeFilter == null,
                        onClick = { vm.selectTypeFilter(null) },
                    )
                }
                items(listOf(MediaType.MOVIE, MediaType.TV_SHOW), key = { "type_${it.name}" }) { mediaType ->
                    KurumiChip(
                        label = mediaType.displayName,
                        selected = state.selectedTypeFilter == mediaType,
                        onClick = {
                            vm.selectTypeFilter(if (state.selectedTypeFilter == mediaType) null else mediaType)
                        },
                        icon = if (mediaType.defaultEpisodic) R.drawable.px_tv else R.drawable.px_video,
                    )
                }
            }

            ScanStatusBanner(
                scanState = state.scanState,
                onRetry = vm::syncIncremental,
            )

            if (state.items.isEmpty()) {
                EmptyLibraryState(
                    title = "Nothing here",
                    subtitle = "Try a different search or type.",
                    primaryAction = "Reset" to {
                        vm.updateSearchQuery("")
                        vm.selectTypeFilter(null)
                    },
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 118.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp + navBarClearance()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.items, key = { it.item.id }) { entry ->
                        val fid = entry.item.driveFileId
                        val prog = if (fid != null) state.progressByFileId[fid]?.fraction ?: 0f else 0f
                        PosterCard(
                            entry = entry,
                            progressFraction = prog,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenDetails(entry.item.id) },
                        )
                    }
                }
            }
        }
    }
}
