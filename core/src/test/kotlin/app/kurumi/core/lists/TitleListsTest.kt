package app.kurumi.core.lists

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleListsTest {
    private class MemStore(var text: String? = null) : TitleListStore {
        override fun load() = text?.let(TitleListSnapshot::decode)
        override fun save(snapshot: TitleListSnapshot) { text = snapshot.encode() }
    }

    @Test
    fun legacyArrayFormatLoadsWithoutLoss() {
        val legacy = """[{"title":"Heat","id":"a","shelf":"LIKED","imdbId":"tt0113277","year":1995},{"title":"Old","id":"b","shelf":"WATCHED"}]"""
        val lists = TitleLists(MemStore(legacy), seed = { error("must not seed") })
        assertEquals(listOf("a", "b"), lists.titles.value.map { it.id })
        assertEquals(Shelf.LIKED, lists.titles.value[0].shelf)
        assertEquals(0L, lists.titles.value[0].updatedAt)
    }

    @Test
    fun seedsOnceThenStampsSavesAndTombstonesRemovals() {
        var now = 100L
        val store = MemStore()
        val lists = TitleLists(store, seed = { listOf("Heat") }, clock = { now })
        val heat = lists.titles.value.single()

        now = 200L
        lists.save(SavedTitle(title = "heat", imdbId = "tt1", shelf = Shelf.LIKED)) // matched by title, same entry
        assertEquals(heat.id, lists.titles.value.single().id)
        assertEquals(200L, lists.titles.value.single().updatedAt)

        now = 300L
        lists.save(lists.titles.value.single()) // no change -> no new stamp
        assertEquals(200L, lists.titles.value.single().updatedAt)

        lists.remove(heat.id)
        assertTrue(lists.titles.value.isEmpty())
        val tomb = store.load()!!.titles.single()
        assertTrue(tomb.removed)
        assertEquals(300L, tomb.updatedAt)

        // reload from the store: tombstone stays hidden, nothing is re-seeded
        assertTrue(TitleLists(store, seed = { listOf("Heat") }).titles.value.isEmpty())

        now = 400L
        lists.save(heat) // a stale copy revives the same id instead of duplicating it
        assertEquals(1, store.load()!!.titles.size)
        assertEquals(false, store.load()!!.titles.single().removed)
    }

    @Test
    fun missingStoreReturnsNull() = assertNull(MemStore().load())
}
