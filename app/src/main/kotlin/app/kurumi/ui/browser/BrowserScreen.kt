package app.kurumi.ui.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import app.kurumi.R
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.model.DriveItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaType
import app.kurumi.core.ui.BrowserState
import app.kurumi.core.ui.BrowserViewModel
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    onPlay: (DriveItem) -> Unit,
    onBack: (() -> Unit)? = null,
    vm: BrowserViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showSectionDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = state.canGoUp) { vm.goUp() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_back),
                                contentDescription = "Back to Library",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                },
                title = { Text("Drive Folders", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) },
                actions = {
                    IconButton(onClick = vm::reload) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_refresh),
                            contentDescription = "Refresh",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            val current = state.current
            if (current != null && current.id != "root") {
                val section = state.currentSection
                ExtendedFloatingActionButton(
                    onClick = { showSectionDialog = true },
                    icon = {
                        Image(
                            bitmap = ImageBitmap.imageResource(if (section != null) R.drawable.kurumi_expr_wink else R.drawable.pixel_folder),
                            contentDescription = null,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    text = {
                        Text(
                            if (section != null) {
                                "Section: ${section.type.displayName}"
                            } else {
                                "Set Library Section"
                            },
                            fontFamily = FontFamily.Monospace,
                        )
                    },
                    containerColor = if (section != null) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Breadcrumbs(state, onClick = vm::goTo)
            PullToRefreshBox(
                isRefreshing = state.loading && state.items.isNotEmpty(),
                onRefresh = vm::reload,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.loading && state.items.isEmpty() -> CenterMessage("Loading your Drive…", loading = true)
                    state.authRequired -> CenterMessage("Google sign-in needed.", action = "Retry" to vm::start)
                    state.error != null -> CenterMessage(state.error!!, action = "Retry" to vm::reload)
                    state.items.isEmpty() -> CenterMessage(
                        "No folders or videos here yet.\nDrop movies into G:\\My Drive\\Kurumi on your PC.",
                    )
                    else -> FileList(
                        items = state.items,
                        sectionsByFolderId = state.sectionsByFolderId,
                        onOpen = vm::open,
                        onPlay = onPlay,
                    )
                }
            }
        }
    }

    if (showSectionDialog) {
        val current = state.current
        if (current != null) {
            AssignSectionDialog(
                folderName = current.name,
                currentType = state.currentSection?.type,
                onSelectType = { type ->
                    vm.setCurrentFolderSection(type)
                    showSectionDialog = false
                },
                onRemoveSection = {
                    vm.removeCurrentFolderSection()
                    showSectionDialog = false
                },
                onDismiss = { showSectionDialog = false },
            )
        }
    }
}

@Composable
private fun AssignSectionDialog(
    folderName: String,
    currentType: MediaType?,
    onSelectType: (MediaType) -> Unit,
    onRemoveSection: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign \"$folderName\" to Library") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose what kind of media this Drive folder contains. Kurumi will crawl it and parse all filenames.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                MediaType.entries.forEach { type ->
                    val selected = type == currentType
                    if (selected) {
                        Button(
                            onClick = { onSelectType(type) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${type.displayName} (Current)")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelectType(type) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(type.displayName)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            if (currentType != null) {
                TextButton(onClick = onRemoveSection) {
                    Text("Remove from Library", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

@Composable
private fun Breadcrumbs(state: BrowserState, onClick: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(state.path) { index, folder ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.pixel_chevron_right),
                        contentDescription = null,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(12.dp),
                    )
                }
                AssistChip(onClick = { onClick(index) }, label = { Text(folder.name, maxLines = 1, fontFamily = FontFamily.Monospace) })
            }
        }
    }
}

@Composable
private fun FileList(
    items: List<DriveItem>,
    sectionsByFolderId: Map<String, LibrarySection>,
    onOpen: (DriveItem) -> Unit,
    onPlay: (DriveItem) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        items(items, key = { it.viaShortcutId ?: it.id }) { item ->
            val section = if (item.isFolder) sectionsByFolderId[item.id] else null
            ListItem(
                modifier = Modifier.clickable { if (item.isFolder) onOpen(item) else onPlay(item) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                leadingContent = {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val iconRes = if (item.isFolder) {
                                if (section != null) R.drawable.pixel_book else R.drawable.pixel_folder
                            } else {
                                R.drawable.pixel_cat_head
                            }
                            Image(
                                bitmap = ImageBitmap.imageResource(iconRes),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                },
                headlineContent = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    when {
                        section != null -> Text(
                            "Library Section · ${section.type.displayName}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        item.size != null -> Text(formatSize(item.size!!))
                    }
                },
                trailingContent = {
                    Image(
                        bitmap = ImageBitmap.imageResource(if (item.isFolder) R.drawable.pixel_chevron_right else R.drawable.pixel_play),
                        contentDescription = if (item.isFolder) "Open" else "Play",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun CenterMessage(
    text: String,
    loading: Boolean = false,
    action: Pair<String, () -> Unit>? = null,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (loading) {
                    androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp)
                    Spacer(Modifier.height(16.dp))
                }
                Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                action?.let { (label, onClick) ->
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onClick) { Text(label) }
                }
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
