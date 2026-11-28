package app.kurumi.desktop.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.Shelf
import app.kurumi.core.lists.visibleShelves
import app.kurumi.core.metadata.MetadataMatcher
import app.kurumi.core.model.MediaItem
import app.kurumi.desktop.AppGraph
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_arrow_left
import app.kurumi.ui.res.px_close
import app.kurumi.ui.res.px_play
import app.kurumi.ui.res.px_plus
import app.kurumi.ui.res.px_search
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.KurumiChip
import app.kurumi.ui.theme.KurumiDuotone
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.SealStamp
import app.kurumi.ui.theme.VhsBox
import app.kurumi.ui.theme.spineColorFor
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.painterResource
import java.util.Locale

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

/** Watchlist / Liked shelves (port of the phone's CollectionsScreen). */
@Composable
fun CollectionsScreen(graph: AppGraph, nav: Navigator, shelf: Shelf) {
    val store = graph.lists
    val titles by store.titles.collectAsState()
    val library by graph.libraryVm.state.collectAsState()
    val driveItems = remember(library.allItems) { library.allItems.map { it.item } }
    val drive = remember(driveItems) { DriveIndex(driveItems) }
    val workers = remember { Semaphore(2) }
    val attempted = remember { mutableSetOf<String>() }
    var editingId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var playableOnly by remember { mutableStateOf(false) }
    val editing = titles.find { it.id == editingId }

    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp).widthIn(max = 1600.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircle(40.dp, onClick = { nav.selectShelf(null) }, modifier = Modifier.focusRing().handCursor()) {
                PixelIcon(painterResource(Res.drawable.px_arrow_left), "Back", Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text("Library", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge, color = KurumiText)
            if (searching) {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, placeholder = { Text("Search saved titles") },
                    shape = RoundedCornerShape(3.dp), colors = kurumiFieldColors(), modifier = Modifier.width(320.dp),
                )
            }
            androidx.compose.material3.IconButton(onClick = { searching = !searching; query = "" }, modifier = Modifier.handCursor()) {
                PixelIcon(painterResource(if (searching) Res.drawable.px_close else Res.drawable.px_search), if (searching) "Close search" else "Search", Modifier.size(22.dp))
            }
            androidx.compose.material3.IconButton(onClick = { nav.push(Screen.Imdb(shelf = shelf)) }, modifier = Modifier.handCursor()) {
                PixelIcon(painterResource(Res.drawable.px_plus), "Add title", Modifier.size(22.dp))
            }
        }
        LibraryTabs(graph, shelf, driveItems.size, nav::selectShelf)
        KurumiChip(
            "Playable only", playableOnly, { playableOnly = !playableOnly },
            Modifier.padding(bottom = 8.dp).focusRing(RoundedCornerShape(2.dp)).handCursor(), painterResource(Res.drawable.px_play),
        )

        val visible = titles.filter {
            it.shelf == shelf && it.title.contains(query.trim(), true) && (!playableOnly || drive.match(it) != null)
        }
        val grid = key(shelf) { rememberLazyGridState() }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(170.dp), state = grid,
                contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    val searched = query.isNotBlank()
                    Column(
                        Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            when { searched -> "No matches"; shelf == Shelf.LIKED -> "No liked titles yet"; else -> "Your watchlist is empty" },
                            style = MaterialTheme.typography.titleMedium, color = KurumiText, textAlign = TextAlign.Center,
                        )
                        if (!searched) Text(
                            "Right-click a poster or use Add to list on any title to save it here.",
                            style = MaterialTheme.typography.bodyMedium, color = KurumiTextDim, textAlign = TextAlign.Center,
                        )
                    }
                }
                items(visible.distinctBy { it.id }, key = { it.id }) { title ->
                    val owned = drive.match(title)
                    val cover = title.posterUrl ?: owned?.posterUrl
                    LaunchedEffect(title.id, title.imdbId, cover) {
                        if (cover != null || title.id in attempted) return@LaunchedEffect
                        delay(220)
                        workers.withPermit {
                            val name = title.title.replace(trailingYear, "").trim()
                            val year = title.year ?: trailingYear.find(title.title)?.groupValues?.get(1)?.toIntOrNull()
                            val results = graph.fallback.searchImdb(name)
                            val match = if (title.imdbId != null) results.firstOrNull { it.externalId == "imdb:" + title.imdbId }
                            else MetadataMatcher.exactImdbMatch(name, year, title.isSeries, results)
                            if (match?.posterUrl != null && store.titles.value.firstOrNull { it.id == title.id } == title) {
                                store.save(title.copy(imdbId = match.externalId.removePrefix("imdb:"), year = match.year, isSeries = match.isSeries, posterUrl = match.posterUrl))
                            }
                            attempted.add(title.id)
                        }
                    }
                    val open = { if (owned != null) nav.push(Screen.Details(owned.id)) else nav.push(Screen.Imdb(entry = title)) }
                    Column(Modifier.posterHover()) {
                        VhsBox(
                            Modifier.fillMaxWidth().aspectRatio(2f / 3f).focusRing(RoundedCornerShape(2.dp)).clickable(onClick = open),
                            spineColorFor(title.id),
                        ) {
                            if (cover != null) AsyncImage(
                                cover, title.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = KurumiDuotone,
                            ) else Text(
                                title.title, Modifier.align(Alignment.Center).padding(12.dp), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.titleMedium, color = KurumiText, maxLines = 4, overflow = TextOverflow.Ellipsis,
                            )
                            title.imdbRating?.let { SealStamp(String.format(Locale.US, "%.1f", it), 28.dp, Modifier.align(Alignment.TopEnd).padding(5.dp)) }
                            if (owned != null) GlassBadge(Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                                PixelIcon(painterResource(Res.drawable.px_play), null, Modifier.size(12.dp), tint = KurumiRed)
                                Spacer(Modifier.width(4.dp))
                                Text("On Drive", style = MaterialTheme.typography.labelSmall, color = KurumiRed)
                            }
                        }
                        Text(
                            title.title, Modifier.clickable(onClick = open).padding(top = 10.dp),
                            style = MaterialTheme.typography.titleSmall, color = KurumiText, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        val summary = listOfNotNull((title.year ?: owned?.year)?.toString(), title.imdbRating?.let { "IMDb $it" }, owned?.let { "On Drive" }).joinToString(" · ")
                        if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = KurumiTextDim)
                        TextButton(onClick = { editingId = title.id }) { Text("Manage", color = KurumiRed) }
                    }
                }
            }
            VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }

    if (editing != null) {
        val shape = RoundedCornerShape(3.dp)
        AlertDialog(
            onDismissRequest = { editingId = null }, shape = shape, containerColor = KurumiSurface,
            modifier = Modifier.border(1.dp, KurumiEdge, shape),
            title = { Text(editing.title, color = KurumiText) },
            text = {
                Column {
                    visibleShelves.forEach { group ->
                        TextButton(onClick = { store.save(editing.copy(shelf = group)); editingId = null }) {
                            Text(if (group == editing.shelf) "✓  ${group.label}" else group.label, color = KurumiText)
                        }
                    }
                    TextButton(onClick = { nav.push(Screen.Imdb(editing, rematch = true)); editingId = null }) { Text("Choose match", color = KurumiText) }
                    TextButton(onClick = { store.remove(editing.id); editingId = null }) { Text("Remove from lists", color = KurumiText) }
                }
            },
            confirmButton = { TextButton(onClick = { editingId = null }) { Text("Close", color = KurumiRed) } },
        )
    }
}
