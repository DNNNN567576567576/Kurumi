package app.kurumi.core.sync

import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.lists.TitleLists
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class LastSynced(val epochMs: Long) : SyncStatus
    /** Drive app-data scope not granted (or signed out): show "Turn on sync". */
    data object NeedsPermission : SyncStatus
    data class Error(val message: String) : SyncStatus
}

/**
 * Two-way sync of watch progress and Watchlist/Liked with one [SyncRemote] document.
 * Read remote, merge with the local snapshot ([SyncMerge]), apply only changed entries locally
 * (through the repository / TitleLists so UI flows update), write remote only if it differs.
 * Runs on [scope]; never throws into callers.
 */
class SyncManager(
    private val remote: SyncRemote,
    private val repository: LibraryRepository,
    private val titleLists: TitleLists,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val debounceMs: Long = DEBOUNCE_MS,
) {
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val mutex = Mutex()
    private var pending: Job? = null
    /** Local state right after the last sync, so our own writes do not schedule another sync. */
    @Volatile private var lastLocal: SyncDocument? = null

    /** Schedules a sync after [delayMs]; each call restarts the wait (debounce). */
    @Synchronized
    fun requestSync(delayMs: Long = debounceMs) {
        pending?.cancel()
        // the sync itself runs in its own job so a later request never cancels a write in flight
        pending = scope.launch { delay(delayMs); scope.launch { syncNow() } }
    }

    /** Requests a debounced sync whenever local progress or lists change (not counting our own writes). */
    fun watchLocalChanges(): Job = scope.launch {
        combine(repository.observeAllWatchProgress(), titleLists.titles) { _, _ -> }
            .drop(1)
            .collect { if (readLocal() != lastLocal) requestSync() }
    }

    suspend fun syncNow() {
        mutex.withLock {
            _status.value = SyncStatus.Syncing
            _status.value = try {
                syncOnce()
                SyncStatus.LastSynced(clock())
            } catch (e: CancellationException) {
                _status.value = SyncStatus.Idle
                throw e
            } catch (e: SyncNeedsPermission) {
                SyncStatus.NeedsPermission
            } catch (e: AuthRequiredException) {
                SyncStatus.NeedsPermission
            } catch (e: Exception) {
                SyncStatus.Error(DriveErrors.userMessage(e))
            }
        }
    }

    private suspend fun syncOnce() {
        val local = readLocal()
        val remoteDoc = remote.read()
        val merged = SyncMerge.prune(SyncMerge.merge(local, remoteDoc ?: SyncDocument()), clock())

        repository.applySyncedProgress(
            merged.progress.filter { (id, e) -> local.progress[id] != e }.map { (id, e) -> e.toWatchProgress(id) }
                .let { incoming -> keepNewer(incoming) },
        )
        titleLists.applySynced(merged.titles.values.filter { local.titles[it.id] != it })

        // a newer schema written by a newer app version is never downgraded
        val canWrite = (remoteDoc?.schemaVersion ?: 0) <= SyncDocument.SCHEMA_VERSION
        if (canWrite && remoteDoc?.copy(schemaVersion = SyncDocument.SCHEMA_VERSION) != merged) remote.write(merged)
        lastLocal = readLocal()
    }

    /** Re-checks against the current rows so progress saved while the sync ran is not overwritten. */
    private suspend fun keepNewer(incoming: List<WatchProgress>): List<WatchProgress> {
        if (incoming.isEmpty()) return incoming
        val current = repository.observeAllWatchProgress().first()
        return incoming.filter { new -> current[new.driveFileId].let { it == null || new.updatedAt >= it.updatedAt } }
    }

    private suspend fun readLocal(): SyncDocument =
        SyncDocument.of(repository.observeAllWatchProgress().first().values, titleLists.snapshot())

    companion object {
        const val DEBOUNCE_MS = 20_000L
    }
}
