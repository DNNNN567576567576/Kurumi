package app.kurumi.ui.library

import app.kurumi.ui.res.*
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.core.metadata.CatalogDetails
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.metadata.PublicFallbackClient
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.Shelf
import app.kurumi.core.lists.TitleLists
import app.kurumi.R
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.theme.*
import androidx.compose.foundation.border
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.metadata.MetadataProvider
import app.kurumi.core.model.CastMember
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject

class ImdbActivity : ComponentActivity() {
    companion object {
        fun open(context: Context, entry: SavedTitle? = null, shelf: Shelf = Shelf.WANT, rematch: Boolean = false) {
            context.startActivity(Intent(context, ImdbActivity::class.java).apply {
                entry?.let { putExtra("entry", Json.encodeToString(it)) }
                putExtra("shelf", shelf.name)
                putExtra("rematch", rematch)
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val entry = intent.getStringExtra("entry")?.let { Json.decodeFromString<SavedTitle>(it) }
        setContent {
            KurumiTheme {
                Box(Modifier.fillMaxSize()) {
                    AuroraBackground(Modifier.fillMaxSize())
                    Catalog(entry, Shelf.valueOf(intent.getStringExtra("shelf") ?: Shelf.WANT.name),
                        intent.getBooleanExtra("rematch", false), ::finish)
                    CinemaOverlay()
                }
            }
        }
    }
}

@Serializable
private data class CachedTitle(val details: CatalogDetails, val type: String, val fetchedAt: Long)

private const val DETAILS_MAX_AGE_MS = 24 * 60 * 60 * 1000L

private val catalogJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }

@Composable
private fun Catalog(source: SavedTitle?, defaultShelf: Shelf, rematch: Boolean, close: () -> Unit) {
    val store = koinInject<TitleLists>()
    val client = koinInject<PublicFallbackClient>()
    val titles by store.titles.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(source?.title.orEmpty().replace(Regex(" \\(\\d{4}\\)$"), "")) }
    val context = LocalContext.current
    val cache = remember { context.getSharedPreferences("imdb_catalog", Context.MODE_PRIVATE) }
    val previousId = source?.driveItemId?.let { cache.getString("drive:$it", null) } ?: source?.imdbId
    var selected by rememberSaveable { mutableStateOf(previousId?.takeUnless { rematch }) }
    var autoMatch by rememberSaveable { mutableStateOf(source != null && !rematch) }
    var pickedJson by rememberSaveable { mutableStateOf<String?>(null) }
    val picked = remember(pickedJson) { pickedJson?.let { Json.decodeFromString<MetadataCandidate>(it) } }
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
                val match = app.kurumi.core.metadata.MetadataMatcher.exactImdbMatch(query, year, source?.isSeries, matches)
                if (match != null) {
                    pickedJson = Json.encodeToString(match)
                    selected = match.externalId.removePrefix("imdb:")
                }
            }
            busy = false
        }
    }
    fun back() {
        if (selected != null && (picked != null || rematch)) selected = null else close()
    }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassCircle(size = 40.dp, onClick = ::back) {
                PixelIcon(painter = painterResource(Res.drawable.px_arrow_left), contentDescription = "Back",
                    modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.weight(1f))
            GlassBadge { Text("IMDb", style = MaterialTheme.typography.labelLarge, color = KurumiText) }
        }
        val id = selected
        if (id == null) {
            Text("Find a title", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(query, { autoMatch = false; query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Search movies and series") }, shape = RoundedCornerShape(3.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = KurumiRed, unfocusedBorderColor = KurumiEdge,
                    focusedTextColor = KurumiText, unfocusedTextColor = KurumiText))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!busy && results.isEmpty() && query.isNotBlank()) {
                Text("No results available.", Modifier.padding(top = 16.dp))
                TextButton(onClick = { attempt++ }) { Text("Retry") }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(results.distinctBy { it.externalId }, key = { it.externalId }) { film ->
                    Row(Modifier.fillMaxWidth().clickable {
                        pickedJson = Json.encodeToString(film)
                        selected = film.externalId.removePrefix("imdb:")
                    }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Poster(film.posterUrl, Modifier.size(48.dp, 72.dp))
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(film.title, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(film.year?.toString(), if (film.isSeries) "Series" else "Film").joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (source == null && query.isNotBlank()) TextButton(onClick = {
                store.save(SavedTitle(title = query.trim(), shelf = defaultShelf)); close()
            }) { Text("Save title only") }
        } else {
            val cached = remember(id) {
                cache.getString(id, null)?.let { raw ->
                    runCatching { catalogJson.decodeFromString<CachedTitle>(raw) }.getOrNull()
                }
            }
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
                    val types = listOf(preferred, if (preferred == "series") "movie" else "series")
                    for (type in types) {
                        try {
                            val meta = client.catalogDetails(type, id) ?: continue
                            if (meta.id == id) {
                                cache.edit().putString(id, catalogJson.encodeToString(CachedTitle(meta, type, System.currentTimeMillis()))).apply()
                                details = meta
                                break
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { continue }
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
                if (!loading && sourceRow != null && source?.driveItemId == null &&
                    (film != null || picked != null)) {
                    store.save(sourceRow.copy(title = title, year = year, imdbId = id, posterUrl = poster, imdbRating = rating))
                }
            }
            val repository = koinInject<LibraryRepository>()
            val scope = rememberCoroutineScope()
            var applying by remember(id) { mutableStateOf(false) }
            var applyError by remember(id) { mutableStateOf(false) }
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Poster(poster, Modifier.size(104.dp, 156.dp))
                        Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(title, style = MaterialTheme.typography.headlineMedium)
                            Text(listOfNotNull(year?.toString(), film?.runtime).joinToString(" · "))
                            rating?.let {
                                Text("IMDb  $it / 10", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                source?.driveItemId?.let { itemId ->
                    item {
                        GradientButton(text = if (applying) "Updating…" else "Use for Drive title",
                            modifier = Modifier.fillMaxWidth(), enabled = film != null && !applying, onClick = {
                            applying = true
                            scope.launch {
                                try {
                                    val match = MetadataCandidate(
                                        provider = MetadataProvider.IMDB, externalId = "imdb:$id",
                                        title = title, year = year, isSeries = picked?.isSeries == true,
                                        posterUrl = poster, rating = rating, overview = film?.description,
                                        genres = film?.genres.orEmpty(),
                                        cast = film?.cast.orEmpty().map { CastMember(it) },
                                        runtimeMinutes = film?.runtime?.substringBefore(" ")?.toIntOrNull(),
                                    )
                                    repository.applyCatalogMatch(itemId, match)
                                    cache.edit().putString("drive:$itemId", id).apply()
                                    close()
                                } catch (e: CancellationException) { throw e }
                                catch (_: Exception) { applyError = true }
                                finally { applying = false }
                            }
                        })
                        if (applyError) Text("Couldn’t update this Drive title. Try again.")
                    }
                }
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (!loading && film == null) item {
                    Text("Additional details are unavailable.")
                    TextButton(onClick = { attempt++ }) { Text("Retry") }
                }
                film?.genres?.takeIf { it.isNotEmpty() }?.let { item { Text(it.joinToString("  ·  "), style = MaterialTheme.typography.labelLarge) } }
                film?.description?.let { item { Text(it, style = MaterialTheme.typography.bodyLarge) } }
                val cast = film?.cast.orEmpty().ifEmpty { picked?.cast.orEmpty().map { it.name } }
                if (cast.isNotEmpty()) item { Text("Cast", style = MaterialTheme.typography.titleMedium); Text(cast.take(8).joinToString(", ")) }
                film?.director?.takeIf { it.isNotEmpty() }?.let { item { Text("Director", style = MaterialTheme.typography.titleMedium); Text(it.joinToString(", ")) } }
                item {
                    var menu by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) {
                        GlassPill(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                            PillLabel(existing?.takeIf { it.imdbId == id }?.shelf?.label ?: "Save to list")
                        }
                        DropdownMenu(menu, { menu = false }) {
                            app.kurumi.core.lists.visibleShelves.forEach { group ->
                                DropdownMenuItem(text = { Text(group.label) }, onClick = {
                                    val base = existing ?: source ?: SavedTitle(title = title)
                                    store.save(base.copy(title = title, imdbId = id, year = year, shelf = group, posterUrl = poster, imdbRating = rating))
                                    menu = false
                                })
                            }
                        }
                    }
                    GlassPill(onClick = { autoMatch = false; selected = null }, modifier = Modifier.weight(1f)) {
                        PillLabel("Change match")
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.PillLabel(text: String) = app.kurumi.ui.theme.KeyLabel(text, Modifier.weight(1f))

@Composable
private fun Poster(url: String?, modifier: Modifier) {
    AsyncImage(model = url, contentDescription = null,
        modifier = modifier.clip(RoundedCornerShape(2.dp)).background(KurumiSurface)
            .border(1.dp, KurumiEdge, RoundedCornerShape(2.dp)),
        contentScale = ContentScale.Crop, colorFilter = app.kurumi.ui.theme.KurumiDuotone,)
}
