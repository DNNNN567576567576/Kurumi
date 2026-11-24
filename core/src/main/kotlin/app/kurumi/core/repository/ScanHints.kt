package app.kurumi.core.repository

import app.kurumi.core.drive.DriveChangesBatch
import app.kurumi.core.model.LibrarySection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Disposable scan hints. Missing or stale membership always triggers a crawl. */
class ScanHints(private val directory: File? = null) {
    @Serializable
    private data class Membership(val scannedAt: Long, val ids: Set<String>)

    private val memory = mutableMapOf<String, String>()

    private suspend fun read(key: String): String? = withContext(Dispatchers.IO) {
        if (directory == null) memory[key] else runCatching { File(directory, key).readText() }.getOrNull()
    }

    private suspend fun write(key: String, value: String) = withContext(Dispatchers.IO) {
        if (directory == null) memory[key] = value else {
            directory.mkdirs()
            val target = File(directory, key)
            runCatching {
                val temp = File.createTempFile("scan-", ".tmp", directory)
                try {
                    temp.writeText(value)
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } finally { temp.delete() }
            }
        }
        Unit
    }

    private fun key(folder: String) = UUID.nameUUIDFromBytes(folder.toByteArray()).toString()

    suspend fun record(folder: String, time: Long, ids: Set<String>) =
        write(key(folder), Json.encodeToString(Membership(time, ids)))

    private suspend fun membership(section: LibrarySection): Membership? {
        val content = read(key(section.folderId)) ?: return null
        return runCatching { Json.decodeFromString<Membership>(content) }.getOrNull()
            ?.takeIf { it.scannedAt == section.lastScannedAt }
    }

    suspend fun hasCurrentMembership(section: LibrarySection) = membership(section) != null

    suspend fun affected(section: LibrarySection, changes: DriveChangesBatch): Boolean {
        val index = membership(section) ?: return true
        return changes.removedFileIds.any { it in index.ids } || changes.changedFileIds.any { id ->
            val parents = changes.parentsByFile[id]
            id in index.ids || parents.isNullOrEmpty() || parents.any { it in index.ids }
        }
    }

    suspend fun recentMisses(now: Long): Map<String, Long> {
        val stored = read("misses") ?: return emptyMap()
        return runCatching { Json.decodeFromString<Map<String, Long>>(stored) }.getOrDefault(emptyMap())
            .filterValues { now - it in 0 until 6 * 60 * 60 * 1000L }
    }

    suspend fun saveMisses(values: Map<String, Long>) = write("misses", Json.encodeToString(values))
}
