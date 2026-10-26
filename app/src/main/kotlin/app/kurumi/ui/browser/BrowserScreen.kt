package app.kurumi.ui.browser

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.model.DriveItem
import app.kurumi.core.ui.BrowserState
import app.kurumi.core.ui.BrowserViewModel
import app.kurumi.ui.KurumiWordmark
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    onPlay: (DriveItem) -> Unit,
    vm: BrowserViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler(enabled = state.canGoUp) { vm.goUp() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { KurumiWordmark(24) },
                actions = {
                    IconButton(onClick = vm::reload) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            val current = state.current
            if (current != null && current.id != "root") {
                val picked = state.pickedFolderId == current.id
                ExtendedFloatingActionButton(
                    onClick = vm::pickCurrentFolder,
                    icon = { Icon(if (picked) Icons.Filled.CheckCircle else Icons.Outlined.FolderOpen, null) },
                    text = { Text(if (picked) "Library folder" else "Use as library folder") },
                    containerColor = if (picked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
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
                    else -> FileList(state.items, onOpen = vm::open, onPlay = onPlay)
                }
            }
        }
    }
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
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AssistChip(onClick = { onClick(index) }, label = { Text(folder.name, maxLines = 1) })
            }
        }
    }
}

@Composable
private fun FileList(items: List<DriveItem>, onOpen: (DriveItem) -> Unit, onPlay: (DriveItem) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        items(items, key = { it.viaShortcutId ?: it.id }) { item ->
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
                            Icon(
                                if (item.isFolder) Icons.Filled.Folder else Icons.Filled.Movie,
                                contentDescription = null,
                                tint = if (item.isFolder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                headlineContent = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                supportingContent = item.size?.let { { Text(formatSize(it)) } },
                trailingContent = {
                    Icon(
                        if (item.isFolder) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.PlayArrow,
                        contentDescription = if (item.isFolder) "Open" else "Play",
                    )
                },
            )
        }
    }
}

@Composable
private fun CenterMessage(text: String, loading: Boolean = false, action: Pair<String, () -> Unit>? = null) {
    // LazyColumn so pull-to-refresh also works on empty/error states.
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return String.format(Locale.US, if (i >= 3) "%.2f %s" else "%.0f %s", v, units[i])
}
