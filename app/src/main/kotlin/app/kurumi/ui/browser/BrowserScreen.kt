package app.kurumi.ui.browser

import androidx.compose.foundation.layout.statusBarsPadding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.R
import app.kurumi.core.model.DriveItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaType
import app.kurumi.core.ui.BrowserState
import app.kurumi.core.ui.BrowserViewModel
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiOnAccent
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiPanel
import app.kurumi.ui.theme.KurumiButton
import app.kurumi.ui.theme.navBarClearance
import app.kurumi.ui.theme.KurumiPanelSolid
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.glass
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
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    GlassCircle(size = 40.dp, onClick = onBack) {
                        PixelIcon(
                            painter = painterResource(R.drawable.px_arrow_left),
                            contentDescription = "Back to Library",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    "Folders",
                    style = MaterialTheme.typography.titleLarge,
                    color = KurumiText,
                    modifier = Modifier.weight(1f),
                )
                GlassCircle(size = 40.dp, onClick = vm::reload) {
                    PixelIcon(
                        painter = painterResource(R.drawable.px_reload),
                        contentDescription = "Refresh",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        floatingActionButton = {
            val current = state.current
            if (current != null && current.id != "root") {
                val section = state.currentSection
                val pillShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .padding(bottom = navBarClearance() - 16.dp)
                        .clip(pillShape)
                        .then(
                            if (section != null) {
                                Modifier
                                    .background(KurumiPanel.copy(alpha = 0.78f))
                                    .border(1.dp, KurumiEdge, pillShape)
                            } else {
                                Modifier.background(KurumiButton)
                            },
                        )
                        .clickable { showSectionDialog = true }
                        .padding(horizontal = 20.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (section != null) {
                        Image(
                            painter = painterResource(R.drawable.kurumi_expr_wink),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        PixelIcon(
                            painter = painterResource(R.drawable.px_folder),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = KurumiOnAccent,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (section != null) {
                            "Section: ${section.type.displayName}"
                        } else {
                            "Set library section"
                        },
                        color = if (section != null) KurumiText else KurumiOnAccent,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Breadcrumbs(state, onClick = vm::goTo)
            Spacer(Modifier.height(8.dp))
            PullToRefreshBox(
                isRefreshing = state.loading && state.items.isNotEmpty(),
                onRefresh = vm::reload,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.loading && state.items.isEmpty() -> CenterMessage("Loading your cloud…", loading = true)
                    state.authRequired -> CenterMessage("Cloud sign-in needed.", action = "Retry" to vm::start)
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
    val dialogShape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KurumiPanel.copy(alpha = 0.92f),
        shape = dialogShape,
        modifier = Modifier.border(1.dp, KurumiEdge, dialogShape),
        titleContentColor = KurumiText,
        textContentColor = KurumiTextDim,
        title = {
            Text(
                "Assign \"$folderName\" to Library",
                color = KurumiText,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Choose what kind of media this folder contains. Kurumi will crawl it and parse all filenames.",
                    style = MaterialTheme.typography.bodySmall,
                    color = KurumiTextDim,
                )
                MediaType.entries.forEach { type ->
                    val selected = type == currentType
                    if (selected) {
                        GradientButton(
                            text = "${type.displayName} (Current)",
                            onClick = { onSelectType(type) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        GlassPill(
                            onClick = { onSelectType(type) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                type.displayName,
                                color = KurumiText,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = KurumiRed) }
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
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(state.path) { index, folder ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    PixelIcon(
                        painter = painterResource(R.drawable.px_chevron_right),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(12.dp),
                    )
                }
                KurumiChip(
                    label = folder.name,
                    selected = index == state.path.lastIndex,
                    onClick = { onClick(index) },
                )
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
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp + navBarClearance()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.viaShortcutId ?: it.id }) { item ->
            val section = if (item.isFolder) sectionsByFolderId[item.id] else null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(14.dp))
                    .clickable { if (item.isFolder) onOpen(item) else onPlay(item) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KurumiSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    val rowIcon = if (item.isFolder) {
                        if (section != null) R.drawable.px_library else R.drawable.px_folder
                    } else {
                        R.drawable.px_video
                    }
                    PixelIcon(
                        painter = painterResource(rowIcon),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.name,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        color = KurumiText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    when {
                        section != null -> Text(
                            "Library Section · ${section.type.displayName}",
                            color = KurumiRed,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        item.size != null -> Text(
                            formatSize(item.size!!),
                            color = KurumiTextDim,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                PixelIcon(
                    painter = painterResource(if (item.isFolder) R.drawable.px_chevron_right else R.drawable.px_play),
                    contentDescription = if (item.isFolder) "Open" else "Play",
                    modifier = Modifier.size(16.dp),
                )
            }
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
                    CircularProgressIndicator(color = KurumiRed, strokeWidth = 2.dp)
                    Spacer(Modifier.height(16.dp))
                }
                Text(text, textAlign = TextAlign.Center, color = KurumiTextDim)
                action?.let { (label, onClick) ->
                    Spacer(Modifier.height(16.dp))
                    GradientButton(text = label, onClick = onClick)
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
