package app.kurumi.core.sync

import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.FakeTokenProvider
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.TitleListSnapshot
import app.kurumi.core.lists.TitleListStore
import app.kurumi.core.lists.TitleLists
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.repository.FakeLibraryLocalDataSource
import app.kurumi.core.repository.LibraryRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SyncManagerTest {
    private class FakeRemote(var doc: SyncDocument? = null) : SyncRemote {
        var reads = 0
        var writes = 0
        var active = 0
        var maxActive = 0
        var gate: CompletableDeferred<Unit>? = null
        var fail: Exception? = null
        override suspend fun read(): SyncDocument? {
            fail?.let { throw it }
            reads++; active++; maxActive = maxOf(maxActive, active)
            gate?.await()
            active--
            return doc
        }
        override suspend fun write(doc: SyncDocument) { writes++; this.doc = doc }
    }

    private class MemStore : TitleListStore {
        var snap: TitleListSnapshot? = null
        override fun load() = snap
        override fun save(snapshot: TitleListSnapshot) { snap = snapshot }
    }

    private val local = FakeLibraryLocalDataSource()
    private val repo = LibraryRepository(
        DriveApi(HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }), DriveCallExecutor(FakeTokenProvider())),
        local,
        clock = { 1_000L },
    )
    private val lists = TitleLists(MemStore(), clock = { 1_000L })

    private fun TestScope.manager(remote: SyncRemote) = SyncManager(remote, repo, lists, backgroundScope, clock = { 5_000L })

    @Test
    fun `two-way merge applies remote locally and writes the union remotely`() = runTest {
        repo.saveWatchProgress("local-file", "m1", 50_000, 100_000)
        lists.save(SavedTitle("Local", "a"))
        val remote = FakeRemote(
            SyncDocument(
                progress = mapOf(
                    "remote-file" to ProgressEntry("m2", 20_000, 100_000, false, 900),
                    "local-file" to ProgressEntry("m1", 0, 0, false, 500, removed = true), // older: loses
                ),
                titles = mapOf("b" to SavedTitle("Remote", "b", updatedAt = 900)),
            ),
        )
        val sync = manager(remote)
        sync.syncNow()

        assertEquals(SyncStatus.LastSynced(5_000), sync.status.value)
        assertEquals(setOf("local-file", "remote-file"), repo.observeWatchProgress().first().keys)
        assertEquals(setOf("a", "b"), lists.titles.value.map { it.id }.toSet())
        assertEquals(1, remote.writes)
        assertEquals(setOf("local-file", "remote-file"), remote.doc!!.progress.keys)
        assertTrue(!remote.doc!!.progress["local-file"]!!.removed)

        // nothing changed: no second write
        sync.syncNow()
        assertEquals(1, remote.writes)
    }

    @Test
    fun `remote tombstone hides local progress`() = runTest {
        repo.saveWatchProgress("f", "m1", 50_000, 100_000) // updatedAt 1000
        val sync = manager(FakeRemote(SyncDocument(progress = mapOf("f" to ProgressEntry("m1", updatedAt = 2_000, removed = true)))))
        sync.syncNow()
        assertTrue(repo.observeWatchProgress().first().isEmpty())
        assertTrue(local.observeWatchProgress().first()["f"]!!.removed)
    }

    @Test
    fun `newer schema is merged locally but never overwritten`() = runTest {
        val remote = FakeRemote(SyncDocument(schemaVersion = 2, progress = mapOf("f" to ProgressEntry("m", 1, 2, false, 3))))
        repo.saveWatchProgress("g", "m", 50_000, 100_000)
        manager(remote).syncNow()
        assertEquals(0, remote.writes)
        assertEquals(setOf("f", "g"), repo.observeAllWatchProgress().first().keys)
    }

    @Test
    fun `errors become status and never throw`() = runTest {
        val remote = FakeRemote().apply { fail = SyncNeedsPermission() }
        val sync = manager(remote)
        sync.syncNow()
        assertEquals(SyncStatus.NeedsPermission, sync.status.value)
        remote.fail = IllegalStateException("boom")
        sync.syncNow()
        assertIs<SyncStatus.Error>(sync.status.value)
    }

    @Test
    fun `requestSync debounces bursts into one sync`() = runTest {
        val remote = FakeRemote()
        val sync = manager(remote)
        repeat(5) { sync.requestSync(); advanceTimeBy(5_000) }
        assertEquals(0, remote.reads)
        advanceTimeBy(SyncManager.DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(1, remote.reads)
    }

    @Test
    fun `concurrent syncs never overlap`() = runTest {
        val remote = FakeRemote().apply { gate = CompletableDeferred() }
        val sync = manager(remote)
        val a = launch { sync.syncNow() }
        val b = launch { sync.syncNow() }
        runCurrent()
        assertEquals(SyncStatus.Syncing, sync.status.value)
        remote.gate!!.complete(Unit)
        a.join(); b.join()
        assertEquals(1, remote.maxActive)
        assertEquals(2, remote.reads)
    }

    @Test
    fun `local changes schedule a sync but the sync's own writes do not`() = runTest {
        val remote = FakeRemote(SyncDocument(progress = mapOf("r" to ProgressEntry("m", 1, 2, false, 3))))
        val sync = manager(remote)
        sync.watchLocalChanges()
        runCurrent()
        sync.syncNow() // applies "r" locally -> must not reschedule
        advanceTimeBy(SyncManager.DEBOUNCE_MS * 2); runCurrent()
        assertEquals(1, remote.reads)

        local.upsertWatchProgress(WatchProgress("x", "m", 1, 2, false, 10))
        runCurrent()
        advanceTimeBy(SyncManager.DEBOUNCE_MS + 1); runCurrent()
        assertEquals(2, remote.reads)
    }
}
