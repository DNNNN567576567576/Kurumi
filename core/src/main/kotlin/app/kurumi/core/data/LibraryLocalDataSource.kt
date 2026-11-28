package app.kurumi.core.data

import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.WatchProgress
import kotlinx.coroutines.flow.Flow

/**
 * Platform-independent persistence contract for libraries, media items, seasons,
 * episodes, and watch progress.
 */
interface LibraryLocalDataSource {
    fun observeSections(): Flow<List<LibrarySection>>
    fun observeItemsWithSeasons(sectionFolderId: String? = null): Flow<List<MediaItemWithSeasons>>
    fun observeItemWithSeasons(itemId: String): Flow<MediaItemWithSeasons?>
    /** All progress rows keyed by driveFileId, tombstones ([WatchProgress.removed]) included. */
    fun observeWatchProgress(): Flow<Map<String, WatchProgress>>

    suspend fun getSections(): List<LibrarySection>
    suspend fun upsertSection(section: LibrarySection)
    suspend fun updateSectionChangesToken(folderId: String, changesToken: String?, scannedAt: Long)
    suspend fun removeSection(folderId: String)

    suspend fun getItemWithSeasons(itemId: String): MediaItemWithSeasons?
    suspend fun findItemByDriveFileId(driveFileId: String): MediaItemWithSeasons?
    suspend fun getUnmatchedItems(): List<MediaItemWithSeasons>
    suspend fun updateItemAndEpisodes(item: MediaItem, episodes: List<EpisodeItem>)

    suspend fun getWatchProgress(driveFileId: String): WatchProgress?
    suspend fun upsertWatchProgress(progress: WatchProgress)
    suspend fun upsertWatchProgress(progress: List<WatchProgress>) = progress.forEach { upsertWatchProgress(it) }

    /**
     * Atomically replaces the scanned items and episodes for [sectionFolderId],
     * preserving any existing metadata/overrides for items with the same ID.
     */
    suspend fun replaceSectionContent(
        sectionFolderId: String,
        items: List<MediaItem>,
        episodes: List<EpisodeItem>,
        scannedAt: Long,
        changesStartPageToken: String? = null,
    )
}
