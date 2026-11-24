package app.kurumi.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.metadata.PublicFallbackClient
import app.kurumi.core.model.MediaItem
import app.kurumi.data.SavedTitle
import app.kurumi.data.Shelf
import app.kurumi.data.TitleLists
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.navBarClearance
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

@Composable
fun TitleListActions(item: MediaItem) {
    val lists = koinInject<TitleLists>()
    val titles by lists.titles.collectAsStateWithLifecycle()
    val saved = titles.firstOrNull { it.driveItemId == item.id }
        ?: titles.singleOrNull { it.driveItemId == null && it.title.equals(item.title, true) &&
            (it.year == null || it.year == item.year) }
    val entry = saved ?: SavedTitle(title = item.title, year = item.year)
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            TextButton(onClick = { menu = true }) { Text(saved?.shelf?.label ?: "Add to list") }
            DropdownMenu(menu, { menu = false }) {
                Shelf.entries.forEach { shelf ->
                    DropdownMenuItem(text = { Text(shelf.label) }, onClick = {
                        lists.save(entry.copy(shelf = shelf, driveItemId = item.id))
                        menu = false
                    })
                }
            }
        }
        TextButton(onClick = { ImdbActivity.open(context, entry.copy(driveItemId = item.id, isSeries = item.isSeries)) }) { Text("IMDb") }
    }
}

@Composable
fun CollectionsScreen(onBack: () -> Unit) {
    val store = koinInject<TitleLists>()
    val titles by store.titles.collectAsStateWithLifecycle()
    var shelf by rememberSaveable { mutableStateOf(Shelf.WANT) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = titles.find { it.id == editingId }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Library") }
            Text("My lists", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { ImdbActivity.open(context, shelf = shelf) }) { Text("Add title") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Shelf.entries.toList()) { group ->
                KurumiChip("${group.label} · ${titles.count { it.shelf == group }}", group == shelf, { shelf = group })
            }
        }
        val visible = titles.filter { it.shelf == shelf }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(138.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = navBarClearance()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("No titles in this list yet.", Modifier.padding(vertical = 16.dp))
            }
            val withCovers = visible.filter { it.posterUrl != null }
            items(withCovers, key = { it.id }) { title ->
                Column {
                    AsyncImage(model = title.posterUrl, contentDescription = title.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))
                            .clickable { ImdbActivity.open(context, title) })
                    Text(title.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    Text(listOfNotNull(title.year?.toString(), title.imdbRating?.let { "IMDb $it" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { editingId = title.id }) { Text("Manage") }
                }
            }
            items(visible.filter { it.posterUrl == null }, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { title ->
                Row(Modifier.fillMaxWidth().clickable { ImdbActivity.open(context, title) }.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(title.title, Modifier.weight(1f))
                    TextButton(onClick = { editingId = title.id }) { Text("Manage") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            }
        }
    }
    if (editing != null) {
        AlertDialog(onDismissRequest = { editingId = null }, title = { Text(editing.title) }, text = {
            Column {
                Shelf.entries.forEach { group ->
                    TextButton(onClick = { store.save(editing.copy(shelf = group)); editingId = null }) {
                        Text(if (group == editing.shelf) "✓  ${group.label}" else group.label)
                    }
                }
                TextButton(onClick = { ImdbActivity.open(context, editing, rematch = true); editingId = null }) { Text("Choose IMDb match") }
                TextButton(onClick = { store.remove(editing.id); editingId = null }) { Text("Remove from lists") }
            }
        }, confirmButton = { TextButton(onClick = { editingId = null }) { Text("Close") } })
    }
}
