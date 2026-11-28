package app.kurumi.core.sync

import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.Shelf
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncMergeTest {
    private fun p(t: Long, removed: Boolean = false, pos: Long = 10) = ProgressEntry("item", pos, 100, false, t, removed)
    private fun doc(vararg e: Pair<String, ProgressEntry>) = SyncDocument(progress = mapOf(*e))
    private fun merge(a: SyncDocument, b: SyncDocument) = SyncMerge.merge(a, b)

    @Test
    fun `empty sides`() {
        val a = doc("f" to p(5))
        assertEquals(a, merge(a, SyncDocument()))
        assertEquals(a, merge(SyncDocument(), a))
        assertEquals(SyncDocument(), merge(SyncDocument(), SyncDocument()))
    }

    @Test
    fun `newer tombstone beats older live and newer live beats older tombstone`() {
        assertTrue(merge(doc("f" to p(1)), doc("f" to p(2, removed = true))).progress["f"]!!.removed)
        assertEquals(p(3), merge(doc("f" to p(3)), doc("f" to p(2, removed = true))).progress["f"])
    }

    @Test
    fun `ties prefer the tombstone then a deterministic pick`() {
        assertTrue(merge(doc("f" to p(2)), doc("f" to p(2, removed = true))).progress["f"]!!.removed)
        assertTrue(merge(doc("f" to p(2, removed = true)), doc("f" to p(2))).progress["f"]!!.removed)
        val x = doc("f" to p(2, pos = 10))
        val y = doc("f" to p(2, pos = 20))
        assertEquals(merge(x, y), merge(y, x))
    }

    @Test
    fun `merge is commutative, associative and idempotent on random docs`() {
        val rnd = Random(42)
        fun randomDoc() = SyncDocument(
            progress = (0 until rnd.nextInt(6)).associate {
                "f${rnd.nextInt(4)}" to p(rnd.nextLong(3), rnd.nextBoolean(), rnd.nextLong(3))
            },
            titles = (0 until rnd.nextInt(4)).associate {
                val id = "t${rnd.nextInt(3)}"
                id to SavedTitle("T", id, Shelf.entries[rnd.nextInt(2)], updatedAt = rnd.nextLong(3), removed = rnd.nextBoolean())
            },
        )
        repeat(500) {
            val a = randomDoc(); val b = randomDoc(); val c = randomDoc()
            assertEquals(merge(a, b), merge(b, a))
            assertEquals(merge(merge(a, b), c), merge(a, merge(b, c)))
            assertEquals(a, merge(a, a))
            assertEquals(merge(a, b), merge(merge(a, b), b))
        }
    }

    @Test
    fun `lists merge per title id`() {
        val local = SyncDocument(titles = mapOf("a" to SavedTitle("A", "a", updatedAt = 5), "b" to SavedTitle("B", "b", updatedAt = 1)))
        val remote = SyncDocument(titles = mapOf("b" to SavedTitle("B", "b", updatedAt = 2, removed = true), "c" to SavedTitle("C", "c", updatedAt = 1)))
        val m = merge(local, remote)
        assertEquals(setOf("a", "b", "c"), m.titles.keys)
        assertTrue(m.titles["b"]!!.removed)
    }

    @Test
    fun `prune drops only old tombstones`() {
        val now = 100L * 24 * 60 * 60 * 1000
        val old = now - SyncDocument.TOMBSTONE_TTL_MS - 1
        val d = doc("old" to p(old, removed = true), "oldLive" to p(old), "fresh" to p(now - 1, removed = true))
        assertEquals(setOf("oldLive", "fresh"), SyncMerge.prune(d, now).progress.keys)
    }

    @Test
    fun `json round trip and unknown fields are ignored`() {
        val d = SyncDocument(
            progress = mapOf("f" to p(7, removed = true)),
            titles = mapOf("a" to SavedTitle("A", "a", Shelf.LIKED, imdbId = "tt1", updatedAt = 3)),
        )
        assertEquals(d, SyncDocument.decode(d.encode()))
        val future = """{"schemaVersion":2,"devices":["x"],"progress":{"f":{"positionMs":5,"updatedAt":9,"rating":3}},"titles":{}}"""
        val parsed = SyncDocument.decode(future)
        assertEquals(2, parsed.schemaVersion)
        assertEquals(ProgressEntry(positionMs = 5, updatedAt = 9), parsed.progress["f"])
        assertEquals("movie:f", parsed.progress["f"]!!.toWatchProgress("f").mediaItemId)
    }
}
