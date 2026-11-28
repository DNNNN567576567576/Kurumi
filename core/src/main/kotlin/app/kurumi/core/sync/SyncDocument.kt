package app.kurumi.core.sync

import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.model.WatchProgress
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One file's progress as stored in the sync file (keyed by driveFileId in [SyncDocument.progress]). */
@Serializable
data class ProgressEntry(
    val itemId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    val updatedAt: Long = 0L,
    val removed: Boolean = false,
)

/**
 * Contents of `kurumi-sync.json` in Drive's appDataFolder.
 * [progress] is keyed by driveFileId, [titles] by [SavedTitle.id] (the shelf is a field of the entry).
 */
@Serializable
data class SyncDocument(
    val schemaVersion: Int = SCHEMA_VERSION,
    val progress: Map<String, ProgressEntry> = emptyMap(),
    val titles: Map<String, SavedTitle> = emptyMap(),
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val SCHEMA_VERSION = 1
        const val TOMBSTONE_TTL_MS = 90L * 24 * 60 * 60 * 1000

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** Unknown (future) fields are ignored. */
        fun decode(text: String): SyncDocument = json.decodeFromString(serializer(), text)

        fun of(progress: Collection<WatchProgress>, titles: Collection<SavedTitle>) = SyncDocument(
            progress = progress.associate {
                it.driveFileId to ProgressEntry(it.mediaItemId, it.positionMs, it.durationMs, it.completed, it.updatedAt, it.removed)
            },
            titles = titles.associateBy { it.id },
        )
    }
}

fun ProgressEntry.toWatchProgress(driveFileId: String) = WatchProgress(
    driveFileId = driveFileId,
    mediaItemId = itemId ?: "movie:$driveFileId", // same fallback id the repository uses for unknown files
    positionMs = positionMs,
    durationMs = durationMs,
    completed = completed,
    updatedAt = updatedAt,
    removed = removed,
)

/**
 * Per-entry last-write-wins merge. Newer [updatedAt] wins; on a tie a tombstone wins (a removal
 * is an explicit intent); a remaining tie (same time, same flag, different content) is broken by
 * comparing toString(), so the result never depends on argument order.
 * Commutative, associative and idempotent.
 */
object SyncMerge {
    fun merge(a: SyncDocument, b: SyncDocument): SyncDocument = SyncDocument(
        progress = mergeMaps(a.progress, b.progress) { it.updatedAt to it.removed },
        titles = mergeMaps(a.titles, b.titles) { it.updatedAt to it.removed },
    )

    /** Drops tombstones older than [SyncDocument.TOMBSTONE_TTL_MS]. */
    fun prune(doc: SyncDocument, now: Long): SyncDocument {
        val cutoff = now - SyncDocument.TOMBSTONE_TTL_MS
        return doc.copy(
            progress = doc.progress.filterValues { !it.removed || it.updatedAt >= cutoff },
            titles = doc.titles.filterValues { !it.removed || it.updatedAt >= cutoff },
        )
    }

    /** True when [a] beats (or equals) [b] under the merge rule. */
    fun <T : Any> wins(a: T, b: T, key: (T) -> Pair<Long, Boolean>): Boolean {
        val (ta, ra) = key(a)
        val (tb, rb) = key(b)
        return when {
            ta != tb -> ta > tb
            ra != rb -> ra
            else -> a.toString() >= b.toString()
        }
    }

    private fun <T : Any> mergeMaps(a: Map<String, T>, b: Map<String, T>, key: (T) -> Pair<Long, Boolean>): Map<String, T> =
        (a.keys + b.keys).associateWith { k ->
            val x = a[k]
            val y = b[k]
            when {
                x == null -> y!!
                y == null -> x
                wins(x, y, key) -> x
                else -> y
            }
        }
}
