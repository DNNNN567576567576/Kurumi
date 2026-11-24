package app.kurumi.data

import android.content.Context
import app.kurumi.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class Shelf(val label: String) {
    WANT("Want to watch"), LIKED("Watched & liked"), WATCHED("Watched")
}

/** Shelves the UI offers. WATCHED stays in the enum only so previously saved entries still deserialize. */
val visibleShelves: List<Shelf> = Shelf.entries - Shelf.WATCHED

@Serializable
data class SavedTitle(
    val title: String,
    val id: String = UUID.randomUUID().toString(),
    val shelf: Shelf = Shelf.WANT,
    val imdbId: String? = null,
    val year: Int? = null,
    val driveItemId: String? = null,
    val posterUrl: String? = null,
    val imdbRating: Double? = null,
    val isSeries: Boolean? = null,
)

class TitleLists(context: Context) {
    private val prefs = context.getSharedPreferences("title_lists", Context.MODE_PRIVATE)
    private val initial = prefs.getString("titles", null)?.let { Json.decodeFromString<List<SavedTitle>>(it) }
        ?: context.resources.openRawResource(R.raw.watchlist).bufferedReader().useLines { lines ->
            lines.map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotEmpty() }.map(::SavedTitle).toList()
        }.also { persist(it) }
    private val mutableTitles = MutableStateFlow(initial)
    val titles = mutableTitles.asStateFlow()

    private fun persist(items: List<SavedTitle>) {
        prefs.edit().putString("titles", Json.encodeToString(items)).apply()
    }

    @Synchronized
    fun save(title: SavedTitle) {
        val items = titles.value
        val existing = items.firstOrNull { it.id == title.id }
            ?: items.firstOrNull { title.imdbId != null && it.imdbId == title.imdbId }
            ?: items.singleOrNull {
                it.title.equals(title.title, ignoreCase = true) &&
                    (it.year == null || title.year == null || it.year == title.year) &&
                    (it.imdbId == null || title.imdbId == null || it.imdbId == title.imdbId) &&
                    (it.driveItemId == null || title.driveItemId == null || it.driveItemId == title.driveItemId)
            }
        val updated = title.copy(id = existing?.id ?: title.id, year = title.year ?: existing?.year,
            imdbId = title.imdbId ?: existing?.imdbId, driveItemId = title.driveItemId ?: existing?.driveItemId)
        val next = if (existing == null) items + updated else items.map { if (it.id == existing.id) updated else it }
        if (next == titles.value) return
        persist(next)
        mutableTitles.value = next
    }

    @Synchronized
    fun remove(id: String) {
        val next = titles.value.filterNot { it.id == id }
        if (next == titles.value) return
        persist(next)
        mutableTitles.value = next
    }
}
