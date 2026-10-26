package app.kurumi.core.data

import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import kotlinx.coroutines.flow.Flow

/**
 * Platform-independent persistence contract for libraries, media items, seasons, and episodes.
 *
 * Implemented by Room on Android (`:app`) and by an in-memory store in `:core` tests.
 */
interface LibraryLocalDataSource {
    fun observeSections(): Flow<List<LibrarySection>>
    fun observeItemsWithSeasons(sectionFolderId: String? = null): Flow<List<MediaItemWithSeasons>>
    fun observeItemWithSeasons(itemId: String): Flow<MediaItemWithSeasons?>

    suspend fun getSections(): List<LibrarySection>
    suspend fun upsertSection(section: LibrarySection)
    suspend fun removeSection(folderId: String)

    suspend fun getItemWithSeasons(itemId: String): MediaItemWithSeasons?
    suspend fun getUnmatchedItems(): List<MediaItemWithSeasons>
    suspend fun updateItemAndEpisodes(item: MediaItem, episodes: List<EpisodeItem>)

    /**
     * Atomically replaces the scanned items and episodes for [sectionFolderId],
     * preserving any existing metadata/overrides for items with the same ID.
     */
    suspend fun replaceSectionContent(
        sectionFolderId: String,
        items: List<MediaItem>,
        episodes: List<EpisodeItem>,
        scannedAt: Long,
    )
}
