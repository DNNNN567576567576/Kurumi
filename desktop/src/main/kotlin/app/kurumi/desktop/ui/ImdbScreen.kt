package app.kurumi.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.Shelf
import app.kurumi.core.lists.visibleShelves
import app.kurumi.core.metadata.CatalogDetails
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.metadata.MetadataMatcher
import app.kurumi.core.metadata.MetadataProvider
import app.kurumi.core.model.CastMember
import app.kurumi.desktop.AppGraph
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_arrow_left
import app.kurumi.ui.theme.GlassBadge
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KeyLabel
import app.kurumi.ui.theme.KurumiDuotone
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.VcrKey
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.painterResource
import java.net.URI

// shortcut: catalog details / drive-title matches are cached in memory only (phone uses SharedPreferences); move to disk if refetching hurts.
private class CachedTitle(val details: CatalogDetails, val type: String, val fetchedAt: Long)
private val detailsCache = HashMap<String, CachedTitle>()
private val driveMatches = HashMap<String, String>()
private const val DETAILS_MAX_AGE_MS = 24 * 60 * 60 * 1000L

fun openInBrowser(url: String) {
    runCatching { java.awt.Desktop.getDesktop().browse(URI(url)) }
}

/** Port of the phone's ImdbActivity "Catalog": find a title, view IMDb details, save to a shelf or rematch a Drive title. */
@Composable
fun ImdbScreen(graph: AppGraph, nav: Navigator, screen: Screen.Imdb) {
    val source = screen.entry
    val defaultShelf = screen.shelf
    val rematch = screen.rematch
    val store = graph.lists
    val client = graph.fallback
    val titles by store.titles.collectAsState()
    var query by remember { mutableStateOf(source?.title.orEmpty().replace(Regex(" \\(\\d{4}\\)$"), "")) }
    val previousId = source?.driveItemId?.let { driveMatches["drive:$it"] } ?: source?.imdbId
    var selected by remember { mutableStateOf(previousId?.takeUnless { rematch }) }
    var autoMatch by remember { mutableStateOf(source != null && !rematch) }
    var picked by remember { mutableStateOf<MetadataCandidate?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var results by remember(query) { mutableStateOf(emptyList<MetadataCandidate>()) }
    var busy by remember(query) { mutableStateOf(false) }

    LaunchedEffect(query, selected, attempt) {
        if (selected == null && query.isNotBlank()) {
            busy = true
            delay(250)
            val matches = client.searchImdb(query)
            val year = source?.year ?: source?.title?.takeLast(5)?.take(4)?.toIntOrNull()
            results = if (year == null) matches else matches.sortedByDescending { it.year == year }
            if (autoMatch) {
                autoMatch = false
                val match = MetadataMatcher.exactImdbMatch(query, year, source?.isSeries, matches)
                if (match != null) { picked = match; selected = match.externalId.removePrefix("imdb:") }
            }
            busy = false
        }
    }
    fun back() { if (selected != null && (picked != null || rematch)) selected = null else nav.pop() }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().widthIn(max = 960.dp).padding(horizontal = 32.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(40.dp, onClick = ::back, modifier = Modifier.focusRing().handCursor()) {
                    PixelIcon(painterResource(Res.drawable.px_arrow_left), "Back", Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                GlassBadge { Text("IMDb", style = MaterialTheme.typography.labelLarge, color = KurumiText) }
            }
            val id = selected
            if (id == null) {
                Text("Find a title", style = MaterialTheme.typography.headlineLarge, color = KurumiText, modifier = Modifier.padding(top = 12.dp))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    query, { autoMatch = false; query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Search movies and series") }, shape = RoundedCornerShape(3.dp), colors = kurumiFieldColors(),
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = KurumiRed, trackColor = KurumiEdge)
                if (!busy && results.isEmpty() && query.isNotBlank()) {
                    Text("No results available.", Modifier.padding(top = 16.dp), color = KurumiTextDim)
                    TextButton(onClick = { attempt++ }) { Text("Retry", color = KurumiRed) }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
                    items(results.distinctBy { it.externalId }, key = { it.externalId }) { film ->
                        Row(
                            Modifier.fillMaxWidth().focusRing().handCursor().clickable { picked = film; selected = film.externalId.removePrefix("imdb:") }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Poster(film.posterUrl, Modifier.size(48.dp, 72.dp))
                            Column(Modifier.padding(start = 14.dp)) {
                                Text(film.title, style = MaterialTheme.typography.titleMedium, color = KurumiText)
                                Text(
                                    listOfNotNull(film.year?.toString(), if (film.isSeries) "Series" else "Film").joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = KurumiTextDim,
                                )
                            }
                        }
                    }
                }
                if (source == null && query.isNotBlank()) TextButton(onClick = {
                    store.save(SavedTitle(title = query.trim(), shelf = defaultShelf)); nav.pop()
                }) { Text("Save title only", color = KurumiRed) }
            } else {
                ImdbDetails(graph, nav, id, source, picked, rematch, titles, attempt, { attempt++ }, { autoMatch = false; selected = null })
            }
        }
    }
}

@Composable
private fun ImdbDetails(
    graph: AppGraph,
    nav: Navigator,
    id: String,
    source: SavedTitle?,
    picked: MetadataCandidate?,
    rematch: Boolean,
    titles: List<SavedTitle>,
    attempt: Int,
    retry: () -> Unit,
    changeMatch: () -> Unit,
) {
    val store = graph.lists
    val client = graph.fallback
    val cached = remember(id) { detailsCache[id] }
    var details by remember(id) { mutableStateOf(cached?.details) }
    var loading by remember(id) { mutableStateOf(true) }
    LaunchedEffect(id, attempt) {
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt in 0 until DETAILS_MAX_AGE_MS && attempt == 0) {
            loading = false
            return@LaunchedEffect
        }
        loading = details == null
        if (id.matches(Regex("tt[0-9]+"))) {
            val preferred = cached?.type ?: if ((picked?.isSeries ?: source?.isSeries) == true) "series" else "movie"
            for (type in listOf(preferred, if (preferred == "series") "movie" else "series")) {
                try {
                    val meta = client.catalogDetails(type, id) ?: continue
                    if (meta.id == id) {
                        detailsCache[id] = CachedTitle(meta, type, System.currentTimeMillis())
                        details = meta
                        break
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { continue }
            }
        }
        loading = false
    }
    val film = details
    val title = film?.name ?: picked?.title ?: source?.title.orEmpty()
    val year = picked?.year ?: film?.releaseInfo?.take(4)?.toIntOrNull() ?: source?.year
    val existing = titles.firstOrNull { it.imdbId == id } ?: titles.firstOrNull { it.id == source?.id }
    val sameMatch = source?.takeIf { it.imdbId == id }
    val poster = film?.poster ?: picked?.posterUrl ?: sameMatch?.posterUrl
    val rating = film?.imdbRating?.toDoubleOrNull()?.takeIf { it > 0 } ?: sameMatch?.imdbRating
    val sourceRow = titles.find { it.id == source?.id }
    LaunchedEffect(id, loading, film) {
        if (!loading && sourceRow != null && source?.driveItemId == null && (film != null || picked != null)) {
            store.save(sourceRow.copy(title = title, year = year, imdbId = id, posterUrl = poster, imdbRating = rating))
        }
    }
    val scope = rememberCoroutineScope()
    var applying by remember(id) { mutableStateOf(false) }
    var applyError by remember(id) { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Poster(poster, Modifier.size(160.dp, 240.dp))
                Column(Modifier.padding(start = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = KurumiText)
                    Text(listOfNotNull(year?.toString(), film?.runtime).joinToString(" · "), color = KurumiTextDim)
                    rating?.let { Text("IMDb  $it / 10", color = KurumiRed) }
                    film?.genres?.takeIf { it.isNotEmpty() }?.let { Text(it.joinToString("  ·  "), style = MaterialTheme.typography.labelLarge, color = KurumiTextDim) }
                }
            }
        }
        if (!rematch && source?.driveItemId == null && id.matches(Regex("tt[0-9]+")) &&
            (picked?.isSeries ?: source?.isSeries ?: detailsCache[id]?.type?.let { it == "series" }) == false
        ) item {
            DownloadProgressPanel(graph, nav, id)
        }
        if (!rematch && (picked?.isSeries ?: source?.isSeries ?: (detailsCache[id]?.type == "series")) && title.isNotBlank()) item { TvPicker(graph, id, title, film?.videos.orEmpty()) }
        source?.driveItemId?.let { itemId ->
            item {
                GradientButton(
                    text = if (applying) "Updating…" else "Use for Drive title",
                    modifier = Modifier.fillMaxWidth().focusRing().handCursor(), enabled = film != null && !applying,
                    onClick = {
                        applying = true
                        scope.launch {
                            try {
                                val match = MetadataCandidate(
                                    provider = MetadataProvider.IMDB, externalId = "imdb:$id", title = title, year = year,
                                    isSeries = picked?.isSeries == true, posterUrl = poster, rating = rating, overview = film?.description,
                                    genres = film?.genres.orEmpty(), cast = film?.cast.orEmpty().map { CastMember(it) },
                                    runtimeMinutes = film?.runtime?.substringBefore(" ")?.toIntOrNull(),
                                )
                                graph.repository.applyCatalogMatch(itemId, match)
                                driveMatches["drive:$itemId"] = id
                                nav.pop()
                            } catch (e: CancellationException) { throw e } catch (_: Exception) { applyError = true } finally { applying = false }
                        }
                    },
                )
                if (applyError) Text("Couldn’t update this Drive title. Try again.", color = MaterialTheme.colorScheme.error)
            }
        }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = KurumiRed, trackColor = KurumiEdge) }
        if (!loading && film == null) item {
            Text("Additional details are unavailable.", color = KurumiTextDim)
            TextButton(onClick = retry) { Text("Retry", color = KurumiRed) }
        }
        film?.description?.let { item { Text(it, style = MaterialTheme.typography.bodyLarge, color = KurumiText.copy(alpha = 0.9f)) } }
        val cast = film?.cast.orEmpty().ifEmpty { picked?.cast.orEmpty().map { it.name } }
        if (cast.isNotEmpty()) item {
            Text("Cast", style = MaterialTheme.typography.titleMedium, color = KurumiText)
            Text(cast.take(8).joinToString(", "), color = KurumiTextDim)
        }
        film?.director?.takeIf { it.isNotEmpty() }?.let {
            item {
                Text("Director", style = MaterialTheme.typography.titleMedium, color = KurumiText)
                Text(it.joinToString(", "), color = KurumiTextDim)
            }
        }
        item {
            var menu by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) {
                    GlassPill(onClick = { menu = true }, modifier = Modifier.fillMaxWidth().focusRing().handCursor()) {
                        KeyLabel(existing?.takeIf { it.imdbId == id }?.shelf?.label ?: "Save to list", Modifier.weight(1f))
                    }
                    DropdownMenu(menu, { menu = false }) {
                        visibleShelves.forEach { group ->
                            DropdownMenuItem(text = { Text(group.label) }, onClick = {
                                val base = existing ?: source ?: SavedTitle(title = title)
                                store.save(base.copy(title = title, imdbId = id, year = year, shelf = group, posterUrl = poster, imdbRating = rating))
                                menu = false
                            })
                        }
                    }
                }
                GlassPill(onClick = changeMatch, modifier = Modifier.weight(1f).focusRing().handCursor()) { KeyLabel("Change match", Modifier.weight(1f)) }
                GlassPill(onClick = { openInBrowser("https://www.imdb.com/title/$id/") }, modifier = Modifier.weight(1f).focusRing().handCursor()) {
                    KeyLabel("Open in browser", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Poster(url: String?, modifier: Modifier) {
    AsyncImage(
        model = url, contentDescription = null,
        modifier = modifier.clip(RoundedCornerShape(2.dp)).background(KurumiSurface).border(1.dp, KurumiEdge, RoundedCornerShape(2.dp)),
        contentScale = ContentScale.Crop, colorFilter = KurumiDuotone,
    )
}
