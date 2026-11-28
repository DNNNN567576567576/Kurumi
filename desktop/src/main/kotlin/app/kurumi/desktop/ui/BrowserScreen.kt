package app.kurumi.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.core.model.DriveItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaType
import app.kurumi.core.ui.BrowserViewModel
import app.kurumi.desktop.AppGraph
import app.kurumi.desktop.player.PlayRequest
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_arrow_left
import app.kurumi.ui.res.px_check
import app.kurumi.ui.res.px_chevron_right
import app.kurumi.ui.res.px_folder
import app.kurumi.ui.res.px_library
import app.kurumi.ui.res.px_play
import app.kurumi.ui.res.px_reload
import app.kurumi.ui.res.px_video
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KeyLabel
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.glass
import app.kurumi.ui.theme.hardShadow
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserScreen(graph: AppGraph, nav: Navigator) {
    val vm = rememberVm(Unit) { BrowserViewModel(graph.drive, graph.localStore, graph.repository) }
    val state by vm.state.collectAsState()
    var showSectionDialog by remember { mutableStateOf(false) }

    // Back walks up a folder before leaving the screen
    DisposableEffect(vm) {
        nav.backHook = { vm.goUp() }
        onDispose { nav.backHook = null }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().widthIn(max = 1000.dp).padding(horizontal = 32.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(40.dp, onClick = { nav.back() }, modifier = Modifier.focusRing().handCursor()) {
                    PixelIcon(painterResource(Res.drawable.px_arrow_left), "Back", Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Folders", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = KurumiText)
                state.current?.takeIf { it.id != "root" }?.let {
                    val section = state.currentSection
                    VcrKey(
                        label = if (section != null) "Section: ${section.type.displayName}" else "Set library section",
                        onClick = { showSectionDialog = true },
                        modifier = Modifier.focusRing().handCursor(),
                        icon = painterResource(if (section != null) Res.drawable.px_check else Res.drawable.px_folder),
                        primary = section == null,
                    )
                    Spacer(Modifier.width(12.dp))
                }
                GlassCircle(40.dp, onClick = vm::reload, modifier = Modifier.focusRing().handCursor()) {
                    PixelIcon(painterResource(Res.drawable.px_reload), "Refresh", Modifier.size(22.dp))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.path.forEachIndexed { index, folder ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (index > 0) PixelIcon(painterResource(Res.drawable.px_chevron_right), null, Modifier.padding(end = 6.dp).size(12.dp))
                        KurumiChip(
                            folder.name, index == state.path.lastIndex, { vm.goTo(index) },
                            Modifier.focusRing(RoundedCornerShape(2.dp)).handCursor(),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            when {
                state.loading && state.items.isEmpty() -> CenterMessage("Loading your cloud…", loading = true)
                state.authRequired -> CenterMessage("Cloud sign-in needed.", action = "Retry" to vm::start)
                state.error != null -> CenterMessage(state.error!!, action = "Retry" to vm::reload)
                state.items.isEmpty() -> CenterMessage("No folders or videos here yet.\nDrop movies into G:\\My Drive\\Kurumi on your PC.")
                else -> FileList(
                    state.items, state.sectionsByFolderId, vm::open,
                    onPlay = { nav.push(Screen.Player(PlayRequest(it.id, it.id, it.name))) },
                )
            }
        }
    }

    if (showSectionDialog) {
        val current = state.current
        if (current != null) {
            AssignSectionDialog(
                folderName = current.name,
                currentType = state.currentSection?.type,
                onSelectType = { vm.setCurrentFolderSection(it); showSectionDialog = false },
                onRemoveSection = { vm.removeCurrentFolderSection(); showSectionDialog = false },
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
    val shape = RoundedCornerShape(3.dp)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = KurumiSurface, shape = shape,
        modifier = Modifier.border(1.dp, KurumiEdge, shape).width(460.dp),
        titleContentColor = KurumiText, textContentColor = KurumiTextDim,
        title = { Text("Assign \"$folderName\" to Library", style = MaterialTheme.typography.titleMedium, color = KurumiText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Choose what kind of media this folder contains. Kurumi will crawl it and parse all filenames.",
                    style = MaterialTheme.typography.bodySmall, color = KurumiTextDim,
                )
                MediaType.entries.forEach { type ->
                    if (type == currentType) {
                        GradientButton("${type.displayName} (Current)", { onSelectType(type) }, Modifier.fillMaxWidth().focusRing().handCursor())
                    } else {
                        GlassPill({ onSelectType(type) }, Modifier.fillMaxWidth().focusRing().handCursor()) {
                            Spacer(Modifier.weight(1f)); KeyLabel(type.displayName); Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = KurumiRed) } },
        dismissButton = {
            if (currentType != null) TextButton(onClick = onRemoveSection) {
                Text("Remove from Library", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun FileList(
    items: List<DriveItem>,
    sectionsByFolderId: Map<String, LibrarySection>,
    onOpen: (DriveItem) -> Unit,
    onPlay: (DriveItem) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items.distinctBy { it.viaShortcutId ?: it.id }, key = { it.viaShortcutId ?: it.id }) { item ->
            val section = if (item.isFolder) sectionsByFolderId[item.id] else null
            Row(
                Modifier.fillMaxWidth().hardShadow(3.dp, 3.dp).focusRing().glass().handCursor()
                    .clickable { if (item.isFolder) onOpen(item) else onPlay(item) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(2.dp)).background(KurumiBg).border(1.dp, KurumiEdge, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val icon = if (item.isFolder) { if (section != null) Res.drawable.px_library else Res.drawable.px_folder } else Res.drawable.px_video
                    PixelIcon(painterResource(icon), null, Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, color = KurumiText, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                    when {
                        section != null -> Text("Library Section · ${section.type.displayName}", color = KurumiRed, style = MaterialTheme.typography.bodySmall)
                        item.size != null -> Text(formatSize(item.size!!), color = KurumiTextDim, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.width(10.dp))
                PixelIcon(
                    painterResource(if (item.isFolder) Res.drawable.px_chevron_right else Res.drawable.px_play),
                    if (item.isFolder) "Open" else "Play", Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun CenterMessage(text: String, loading: Boolean = false, action: Pair<String, () -> Unit>? = null) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) {
                CircularProgressIndicator(color = KurumiRed, strokeWidth = 2.dp)
                Spacer(Modifier.height(16.dp))
            }
            Text(text, textAlign = TextAlign.Center, color = KurumiTextDim)
            action?.let { (label, onClick) ->
                Spacer(Modifier.height(16.dp))
                GradientButton(label, onClick, Modifier.focusRing().handCursor())
            }
        }
    }
}
