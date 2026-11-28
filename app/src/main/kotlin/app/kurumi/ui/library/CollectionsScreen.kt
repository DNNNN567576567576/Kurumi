package app.kurumi.ui.library

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiTextDim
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
import app.kurumi.R
import androidx.compose.ui.res.painterResource
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.SealStamp
import app.kurumi.ui.theme.VhsBox
import app.kurumi.ui.theme.spineColorFor
import java.util.Locale
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.metadata.MetadataMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import app.kurumi.core.metadata.PublicFallbackClient
import app.kurumi.core.model.MediaItem
import app.kurumi.data.SavedTitle
import app.kurumi.data.Shelf
import app.kurumi.data.TitleLists
import app.kurumi.ui.theme.navBarInset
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) {
            VcrKey(
                label = saved?.shelf?.label ?: "Add to list",
                onClick = { menu = true },
                modifier = Modifier.fillMaxWidth(),
                icon = painterResource(if (saved != null) R.drawable.px_check else R.drawable.px_plus),
                primary = false,
            )
            DropdownMenu(menu, { menu = false }) {
                app.kurumi.data.visibleShelves.forEach { shelf ->
                    DropdownMenuItem(text = { Text(shelf.label) }, onClick = {
                        lists.save(entry.copy(shelf = shelf, driveItemId = item.id))
                        menu = false
                    })
                }
            }
        }
        Box(Modifier.weight(1f)) {
            VcrKey(
                label = "IMDb",
                onClick = { ImdbActivity.open(context, entry.copy(driveItemId = item.id, isSeries = item.isSeries)) },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
            )
        }
    }
}

@Composable
internal fun LibraryTabs(selected: Shelf?, driveCount: Int, horizontalInset: Dp = 16.dp, onSelect: (Shelf?) -> Unit) {
    val titles by koinInject<TitleLists>().titles.collectAsStateWithLifecycle()
    val tabs = listOf(null to "On Drive", Shelf.WANT to "Watchlist", Shelf.LIKED to "Liked")
    LazyRow(Modifier.fillMaxWidth().selectableGroup(), contentPadding = PaddingValues(horizontal = horizontalInset, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs) { (shelf, label) ->
            val count = if (shelf == null) driveCount else titles.count { it.shelf == shelf }
            app.kurumi.ui.theme.KurumiChip("$label $count", selected == shelf, { onSelect(shelf) },
                Modifier.semantics { role = Role.Tab })
        }
    }
}

private val trailingYear = Regex(""" \((\d{4})\)$""")

private class DriveIndex(items: List<MediaItem>) {
    private val byId = items.associateBy { it.id }
    private val byTitle = items.groupBy { it.title.lowercase() }

    fun match(saved: SavedTitle): MediaItem? {
        byId[saved.driveItemId]?.let { return it }
        val name = saved.title.replace(trailingYear, "").trim()
        val release = saved.year ?: trailingYear.find(saved.title)?.groupValues?.get(1)?.toIntOrNull()
        return byTitle[name.lowercase()]?.singleOrNull {
            (release == null || it.year == release) && (saved.isSeries == null || it.isSeries == saved.isSeries)
        }
    }
}

@Composable
fun CollectionsScreen(shelf: Shelf, onSelect: (Shelf?) -> Unit, driveItems: List<MediaItem>, onOpenDetails: (String) -> Unit) {
    val store = koinInject<TitleLists>()
    val client = koinInject<PublicFallbackClient>()
    val titles by store.titles.collectAsStateWithLifecycle()
    val drive = remember(driveItems) { DriveIndex(driveItems) }
    val workers = remember { Semaphore(2) }
    val attempted = remember { mutableSetOf<String>() }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val editing = titles.find { it.id == editingId }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Library", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            IconButton(onClick = { searching = !searching; query = "" }) {
                app.kurumi.ui.PixelIcon(androidx.compose.ui.res.painterResource(if (searching) app.kurumi.R.drawable.px_close else app.kurumi.R.drawable.px_search),
                    if (searching) "Close search" else "Search")
            }
            IconButton(onClick = { ImdbActivity.open(context, shelf = shelf) }) {
                app.kurumi.ui.PixelIcon(androidx.compose.ui.res.painterResource(app.kurumi.R.drawable.px_plus), "Add title")
            }
        }
        LibraryTabs(shelf, driveItems.size, onSelect = onSelect)
        if (searching) OutlinedTextField(query, { query = it }, singleLine = true,
            placeholder = { Text("Search saved titles") }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        var playableOnly by rememberSaveable { mutableStateOf(false) }
        app.kurumi.ui.theme.KurumiChip("Playable only", playableOnly, { playableOnly = !playableOnly },
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), app.kurumi.R.drawable.px_play)
        val visible = titles.filter { it.shelf == shelf && it.title.contains(query.trim(), true) &&
            (!playableOnly || drive.match(it) != null) }
        val grid = key(shelf) { rememberLazyGridState() }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(138.dp), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = navBarInset()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                val searched = query.isNotBlank()
                Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(when { searched -> "No matches"; shelf == Shelf.LIKED -> "No liked titles yet"
                        else -> "Your watchlist is empty" }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    if (!searched) Text("Use Add to list on any title to save it here.",
                        style = MaterialTheme.typography.bodyMedium, color = KurumiTextDim, textAlign = TextAlign.Center)
                }
            }
            items(visible, key = { it.id }) { title ->
                val owned = drive.match(title)
                val cover = title.posterUrl ?: owned?.posterUrl
                LaunchedEffect(title.id, title.imdbId, cover) {
                    if (cover != null || title.id in attempted) return@LaunchedEffect
                    delay(220)
                    workers.withPermit {
                        val name = title.title.replace(trailingYear, "").trim()
                        val year = title.year ?: trailingYear.find(title.title)?.groupValues?.get(1)?.toIntOrNull()
                        val results = client.searchImdb(name)
                        val match = if (title.imdbId != null) results.firstOrNull { it.externalId == "imdb:" + title.imdbId }
                            else MetadataMatcher.exactImdbMatch(name, year, title.isSeries, results)
                        if (match?.posterUrl != null && store.titles.value.firstOrNull { it.id == title.id } == title) {
                            store.save(title.copy(imdbId = match.externalId.removePrefix("imdb:"), year = match.year,
                                isSeries = match.isSeries, posterUrl = match.posterUrl))
                        }
                        attempted.add(title.id)
                    }
                }
                val open = { if (owned != null) onOpenDetails(owned.id) else ImdbActivity.open(context, title) }
                Column {
                    VhsBox(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clickable(onClick = open), spineColorFor(title.id)) {
                        if (cover != null) AsyncImage(model = cover, contentDescription = title.title,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = app.kurumi.ui.theme.KurumiDuotone)
                        else Text(title.title, Modifier.align(Alignment.Center).padding(12.dp), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        title.imdbRating?.let { SealStamp("%.1f".format(Locale.US, it), 28.dp, Modifier.align(Alignment.TopEnd).padding(5.dp)) }
                        if (owned != null) app.kurumi.ui.theme.GlassBadge(Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                            app.kurumi.ui.PixelIcon(androidx.compose.ui.res.painterResource(app.kurumi.R.drawable.px_play),
                                null, Modifier.size(12.dp), tint = KurumiRed)
                            Spacer(Modifier.width(4.dp))
                            Text("On Drive", style = MaterialTheme.typography.labelSmall, color = KurumiRed)
                        }
                    }
                    Text(title.title, Modifier.clickable(onClick = open).padding(top = 10.dp),
                        style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val summary = listOfNotNull((title.year ?: owned?.year)?.toString(),
                        title.imdbRating?.let { "IMDb $it" }, owned?.let { "On Drive" }).joinToString(" · ")
                    if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { editingId = title.id }) { Text("Manage") }
                }
            }
        }
    }
    if (editing != null) {
        AlertDialog(onDismissRequest = { editingId = null }, title = { Text(editing.title) }, text = {
            Column {
                app.kurumi.data.visibleShelves.forEach { group ->
                    TextButton(onClick = { store.save(editing.copy(shelf = group)); editingId = null }) {
                        Text(if (group == editing.shelf) "✓  ${group.label}" else group.label)
                    }
                }
                TextButton(onClick = { ImdbActivity.open(context, editing, rematch = true); editingId = null }) { Text("Choose match") }
                TextButton(onClick = { store.remove(editing.id); editingId = null }) { Text("Remove from lists") }
            }
        }, confirmButton = { TextButton(onClick = { editingId = null }) { Text("Close") } })
    }
}
