package app.kurumi.ui.library

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.R
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.LibrarySortOption
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.core.ui.WatchedFilter
import app.kurumi.ui.home.PosterCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryGridScreen(
    vm: LibraryViewModel,
    onOpenDetails: (itemId: String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showSortMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Library (${state.items.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_sort),
                                contentDescription = "Sort library",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            LibrarySortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (state.sortOption == option) "✓ ${option.label}" else option.label,
                                            fontWeight = if (state.sortOption == option) FontWeight.Bold else FontWeight.Normal,
                                            fontFamily = FontFamily.Monospace,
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
                    IconButton(
                        onClick = vm::scanAll,
                        enabled = state.scanState == ScanState.Idle || state.scanState is ScanState.Error,
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_refresh),
                            contentDescription = "Re-scan library",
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
            // Search bar
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = vm::updateSearchQuery,
                placeholder = { Text("Search title, genre, cast…", fontFamily = FontFamily.Monospace) },
                singleLine = true,
                leadingIcon = {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_search),
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.updateSearchQuery("") }) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_clear),
                                contentDescription = "Clear search",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )

            // Type & Watched Filter Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "type_all") {
                    FilterChip(
                        selected = state.selectedTypeFilter == null,
                        onClick = { vm.selectTypeFilter(null) },
                        label = { Text("All Types", fontFamily = FontFamily.Monospace) },
                    )
                }
                items(MediaType.entries, key = { "type_${it.name}" }) { mediaType ->
                    FilterChip(
                        selected = state.selectedTypeFilter == mediaType,
                        onClick = {
                            vm.selectTypeFilter(if (state.selectedTypeFilter == mediaType) null else mediaType)
                        },
                        leadingIcon = {
                            val chipIcon = if (mediaType.defaultEpisodic) R.drawable.pixel_tv else R.drawable.pixel_cat_head
                            Image(
                                bitmap = ImageBitmap.imageResource(chipIcon),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(mediaType.displayName, fontFamily = FontFamily.Monospace) },
                    )
                }
                items(WatchedFilter.entries, key = { "watch_${it.name}" }) { wf ->
                    FilterChip(
                        selected = state.watchedFilter == wf,
                        onClick = { vm.selectWatchedFilter(wf) },
                        leadingIcon = {
                            val exprIcon = when (wf) {
                                WatchedFilter.WATCHED -> R.drawable.kurumi_expr_happy
                                WatchedFilter.UNWATCHED -> R.drawable.kurumi_expr_question
                                WatchedFilter.ALL -> R.drawable.kurumi_expr_wink
                            }
                            Image(
                                bitmap = ImageBitmap.imageResource(exprIcon),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(wf.label, fontFamily = FontFamily.Monospace) },
                    )
                }
            }

            // Genre Filter Row
            if (state.availableGenres.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "genre_all") {
                        FilterChip(
                            selected = state.selectedGenre == null,
                            onClick = { vm.selectGenre(null) },
                            label = { Text("All Genres") },
                        )
                    }
                    items(state.availableGenres, key = { "genre_$it" }) { genre ->
                        FilterChip(
                            selected = state.selectedGenre == genre,
                            onClick = {
                                vm.selectGenre(if (state.selectedGenre == genre) null else genre)
                            },
                            label = { Text(genre) },
                        )
                    }
                }
            }

            ScanStatusBanner(
                scanState = state.scanState,
                onRetry = vm::scanAll,
            )

            if (state.items.isEmpty()) {
                EmptyLibraryState(
                    title = "No matching media",
                    subtitle = "Try clearing your search or filter criteria.",
                    primaryAction = "Reset Filters" to {
                        vm.updateSearchQuery("")
                        vm.selectTypeFilter(null)
                        vm.selectGenre(null)
                        vm.selectWatchedFilter(WatchedFilter.ALL)
                    },
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 115.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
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
