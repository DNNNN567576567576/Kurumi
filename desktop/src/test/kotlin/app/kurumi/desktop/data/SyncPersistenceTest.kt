package app.kurumi.desktop.data

import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.TitleLists
import app.kurumi.core.model.WatchProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncPersistenceTest {
    @Test
    fun `old library json without tombstones loads, and tombstones persist`() = runTest {
        val f = Files.createTempFile("kurumi-old", ".json").toFile().apply { deleteOnExit() }
        f.writeText("""{"watchProgress":[{"driveFileId":"f1","mediaItemId":"movie:f1","positionMs":5,"durationMs":10,"completed":false,"updatedAt":1}]}""")
        val ds = JsonLibraryLocalDataSource(storageFile = f)
        assertFalse(ds.getWatchProgress("f1")!!.removed)

        ds.upsertWatchProgress(listOf(WatchProgress("f1", "movie:f1", 5, 10, false, 2, removed = true), WatchProgress("f2", "m", 1, 2, true, 2)))
        val reloaded = JsonLibraryLocalDataSource(storageFile = f).observeWatchProgress().first()
        assertTrue(reloaded["f1"]!!.removed)
        assertEquals(setOf("f1", "f2"), reloaded.keys)
    }

    @Test
    fun `title lists round-trip through lists json with tombstones`() {
        val f = Files.createTempFile("kurumi-lists", ".json").toFile().apply { delete(); deleteOnExit() }
        val lists = TitleLists(JsonTitleListStore(f))
        lists.save(SavedTitle("Alien", "a"))
        lists.save(SavedTitle("Heat", "h"))
        lists.remove("h")
        val again = TitleLists(JsonTitleListStore(f))
        assertEquals(listOf("a"), again.titles.value.map { it.id })
        assertTrue(again.snapshot().single { it.id == "h" }.removed)
    }
}
