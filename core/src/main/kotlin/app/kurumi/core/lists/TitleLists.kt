package app.kurumi.core.lists

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class Shelf(val label: String) {
    WANT("Want to watch"), LIKED("Watched & liked"), WATCHED("Watched")
}

/** Shelves the UI offers. WATCHED stays in the enum only so previously saved entries still deserialize. */
val visibleShelves: List<Shelf> = Shelf.entries - Shelf.WATCHED

/**
 * One saved title. [updatedAt] (epoch millis, 0 = legacy/seed) and the [removed] tombstone let a
 * sync merge two snapshots per [id] by last-write-wins.
 */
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
    val updatedAt: Long = 0L,
    val removed: Boolean = false,
)

/** Everything persisted for the lists, tombstones included. */
@Serializable
data class TitleListSnapshot(val titles: List<SavedTitle> = emptyList()) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Reads the current object format, or the pre-sync format (a bare JSON array of titles). */
        fun decode(text: String): TitleListSnapshot =
            if (text.trimStart().startsWith("[")) {
                TitleListSnapshot(json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(SavedTitle.serializer()), text))
            } else {
                json.decodeFromString(serializer(), text)
            }
    }
}

/** Platform persistence for [TitleLists]; load returns null when nothing was ever saved. */
interface TitleListStore {
    fun load(): TitleListSnapshot?
    fun save(snapshot: TitleListSnapshot)
}

/** Watchlist / Liked shelves. [titles] holds only live entries; removals are kept as tombstones in the store. */
class TitleLists(
    private val store: TitleListStore,
    seed: () -> List<String> = { emptyList() },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var all: List<SavedTitle> = store.load()?.titles
        ?: seed().map(::SavedTitle).also { store.save(TitleListSnapshot(it)) }
    private val mutableTitles = MutableStateFlow(all.filterNot { it.removed })
    val titles: StateFlow<List<SavedTitle>> = mutableTitles.asStateFlow()

    private fun commit(next: List<SavedTitle>) {
        store.save(TitleListSnapshot(next))
        all = next
        mutableTitles.value = next.filterNot { it.removed }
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
            imdbId = title.imdbId ?: existing?.imdbId, driveItemId = title.driveItemId ?: existing?.driveItemId,
            removed = false, updatedAt = existing?.updatedAt ?: 0L)
        if (updated == existing) return
        val stamped = updated.copy(updatedAt = clock())
        // a stale copy of a removed entry revives its tombstone rather than duplicating the id
        commit(if (existing == null) all.filterNot { it.id == stamped.id } + stamped else all.map { if (it.id == existing.id) stamped else it })
    }

    /** Every entry, tombstones included (for sync). */
    @Synchronized
    fun snapshot(): List<SavedTitle> = all

    /**
     * Applies entries merged by sync. An incoming entry replaces the local one with the same id
     * only if it is at least as new, so a local edit made while the sync ran is never clobbered.
     */
    @Synchronized
    fun applySynced(incoming: List<SavedTitle>) {
        val byId = all.associateBy { it.id }
        val accepted = incoming.filter { new -> byId[new.id].let { it == null || (it != new && new.updatedAt >= it.updatedAt) } }
        if (accepted.isEmpty()) return
        val acceptedById = accepted.associateBy { it.id }
        commit(all.map { acceptedById[it.id] ?: it } + accepted.filter { it.id !in byId })
    }

    @Synchronized
    fun remove(id: String) {
        if (titles.value.none { it.id == id }) return
        val now = clock()
        commit(all.map { if (it.id == id) it.copy(removed = true, updatedAt = now) else it })
    }
}
