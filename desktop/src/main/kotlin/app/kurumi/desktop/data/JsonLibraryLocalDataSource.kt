package app.kurumi.desktop.data

import app.kurumi.core.data.LibraryDedupe
import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.SeasonGroup
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.settings.FolderRef
import app.kurumi.core.settings.LibrarySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class DesktopSnapshot(
    val sections: List<LibrarySection> = emptyList(),
    val items: List<MediaItem> = emptyList(),
    val episodes: List<EpisodeItem> = emptyList(),
    val watchProgress: List<WatchProgress> = emptyList(),
    val pickedFolder: FolderRef? = null,
    val tmdbToken: String = "",
    val metadataLanguage: String = "en-US",
    val imageCacheLimitMb: Int = 500,
    val accessToken: String = "",
)

/**
 * Persists the desktop library, episodes, watch progress, and settings to
 * `~/.kurumi/desktop-library.json` while exposing reactive Flows for Compose Desktop.
 */
class JsonLibraryLocalDataSource(
    private val storageFile: File = File(System.getProperty("user.home"), ".kurumi/desktop-library.json"),
    override val rootFolderName: String = "Kurumi",
) : LibraryLocalDataSource, LibrarySettings {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
    private val mutex = Mutex()

    private var snapshot: DesktopSnapshot = loadFromDisk()

    private val sectionsFlow = MutableStateFlow(snapshot.sections)
    private val itemsWithSeasonsFlow = MutableStateFlow(buildItemsWithSeasons(snapshot.items, snapshot.episodes))
    private val progressFlow = MutableStateFlow(snapshot.watchProgress.associateBy { it.driveFileId })

    private val _pickedFolder = MutableStateFlow(snapshot.pickedFolder)
    override val pickedFolder: StateFlow<FolderRef?> = _pickedFolder.asStateFlow()

    private val _tmdbToken = MutableStateFlow(snapshot.tmdbToken)
    override val tmdbToken: StateFlow<String> = _tmdbToken.asStateFlow()

    private val _metadataLanguage = MutableStateFlow(snapshot.metadataLanguage)
    override val metadataLanguage: StateFlow<String> = _metadataLanguage.asStateFlow()

    private val _imageCacheLimitMb = MutableStateFlow(snapshot.imageCacheLimitMb)
    override val imageCacheLimitMb: StateFlow<Int> = _imageCacheLimitMb.asStateFlow()

    private val _accessToken = MutableStateFlow(snapshot.accessToken)
    val accessTokenFlow: StateFlow<String> = _accessToken.asStateFlow()

    fun setAccessToken(token: String) {
        val trimmed = token.trim()
        _accessToken.value = trimmed
        snapshot = snapshot.copy(accessToken = trimmed)
        saveToDisk(snapshot)
    }

    override fun setPickedFolder(folder: FolderRef?) {
        _pickedFolder.value = folder
        snapshot = snapshot.copy(pickedFolder = folder)
        saveToDisk(snapshot)
    }

    override fun setTmdbToken(token: String) {
        val trimmed = token.trim()
        _tmdbToken.value = trimmed
        snapshot = snapshot.copy(tmdbToken = trimmed)
        saveToDisk(snapshot)
    }

    override fun setMetadataLanguage(language: String) {
        val trimmed = language.trim().ifEmpty { "en-US" }
        _metadataLanguage.value = trimmed
        snapshot = snapshot.copy(metadataLanguage = trimmed)
        saveToDisk(snapshot)
    }

    override fun setImageCacheLimitMb(limitMb: Int) {
        val clamped = limitMb.coerceIn(50, 4000)
        _imageCacheLimitMb.value = clamped
        snapshot = snapshot.copy(imageCacheLimitMb = clamped)
        saveToDisk(snapshot)
    }

    override fun observeSections(): Flow<List<LibrarySection>> = sectionsFlow

    override fun observeItemsWithSeasons(sectionFolderId: String?): Flow<List<MediaItemWithSeasons>> =
        itemsWithSeasonsFlow.map { all ->
            if (sectionFolderId == null) all else all.filter { it.item.sectionFolderId == sectionFolderId }
        }

    override fun observeItemWithSeasons(itemId: String): Flow<MediaItemWithSeasons?> =
        itemsWithSeasonsFlow.map { all -> all.find { it.item.id == itemId } }

    override fun observeWatchProgress(): Flow<Map<String, WatchProgress>> = progressFlow

    override suspend fun getSections(): List<LibrarySection> = mutex.withLock { snapshot.sections }

    override suspend fun upsertSection(section: LibrarySection) = mutex.withLock {
        val updated = snapshot.sections.toMutableList()
        val idx = updated.indexOfFirst { it.folderId == section.folderId }
        if (idx >= 0) updated[idx] = section else updated += section
        updateSnapshot(snapshot.copy(sections = updated))
    }

    override suspend fun updateSectionChangesToken(folderId: String, changesToken: String?, scannedAt: Long) = mutex.withLock {
        val updated = snapshot.sections.map {
            if (it.folderId == folderId) it.copy(changesStartPageToken = changesToken, lastScannedAt = scannedAt) else it
        }
        updateSnapshot(snapshot.copy(sections = updated))
    }

    override suspend fun removeSection(folderId: String) = mutex.withLock {
        val updatedSections = snapshot.sections.filterNot { it.folderId == folderId }
        val updatedItems = snapshot.items.filterNot { it.sectionFolderId == folderId }
        val updatedEps = snapshot.episodes.filterNot { it.sectionFolderId == folderId }
        updateSnapshot(snapshot.copy(sections = updatedSections, items = updatedItems, episodes = updatedEps))
    }

    override suspend fun getItemWithSeasons(itemId: String): MediaItemWithSeasons? = mutex.withLock {
        itemsWithSeasonsFlow.value.find { it.item.id == itemId }
    }

    override suspend fun findItemByDriveFileId(driveFileId: String): MediaItemWithSeasons? = mutex.withLock {
        itemsWithSeasonsFlow.value.find { entry ->
            entry.item.driveFileId == driveFileId || entry.allEpisodes.any { it.driveFileId == driveFileId }
        }
    }

    override suspend fun getUnmatchedItems(): List<MediaItemWithSeasons> = mutex.withLock {
        itemsWithSeasonsFlow.value.filter { it.item.posterUrl == null && !it.item.matchLocked }
    }

    override suspend fun updateItemAndEpisodes(item: MediaItem, episodes: List<EpisodeItem>) = mutex.withLock {
        val updatedItems = snapshot.items.map { if (it.id == item.id) item else it }
        val updatedEps = snapshot.episodes.filterNot { it.mediaItemId == item.id } + episodes
        updateSnapshot(snapshot.copy(items = updatedItems, episodes = updatedEps))
    }

    override suspend fun getWatchProgress(driveFileId: String): WatchProgress? = mutex.withLock {
        progressFlow.value[driveFileId]
    }

    override suspend fun upsertWatchProgress(progress: WatchProgress) = mutex.withLock {
        val updated = snapshot.watchProgress.filterNot { it.driveFileId == progress.driveFileId } + progress
        updateSnapshot(snapshot.copy(watchProgress = updated))
    }

    /** One disk write for a whole sync batch (tombstones included). */
    override suspend fun upsertWatchProgress(progress: List<WatchProgress>) = mutex.withLock {
        val ids = progress.mapTo(HashSet()) { it.driveFileId }
        updateSnapshot(snapshot.copy(watchProgress = snapshot.watchProgress.filterNot { it.driveFileId in ids } + progress))
    }

    override suspend fun replaceSectionContent(
        sectionFolderId: String,
        items: List<MediaItem>,
        episodes: List<EpisodeItem>,
        scannedAt: Long,
        changesStartPageToken: String?,
    ) = mutex.withLock {
        val existingById = snapshot.items.filter { it.sectionFolderId == sectionFolderId }.associateBy { it.id }
        val existingEpsById = snapshot.episodes.filter { it.sectionFolderId == sectionFolderId }.associateBy { it.driveFileId }

        val mergedItems = items.map { incoming ->
            val prev = existingById[incoming.id]
            if (prev != null && (prev.matchLocked || prev.posterUrl != null || prev.tmdbId != null || prev.anilistId != null)) {
                incoming.copy(
                    title = if (prev.matchLocked || prev.posterUrl != null) prev.title else incoming.title,
                    year = prev.year ?: incoming.year,
                    addedAt = prev.addedAt,
                    tmdbId = prev.tmdbId,
                    anilistId = prev.anilistId,
                    posterUrl = prev.posterUrl,
                    backdropUrl = prev.backdropUrl,
                    overview = prev.overview,
                    rating = prev.rating,
                    genres = prev.genres,
                    runtimeMinutes = prev.runtimeMinutes,
                    cast = prev.cast,
                    matchLocked = prev.matchLocked,
                )
            } else {
                incoming.copy(addedAt = prev?.addedAt ?: incoming.addedAt)
            }
        }

        val mergedEps = episodes.map { incoming ->
            val prev = existingEpsById[incoming.driveFileId]
            if (prev != null && (prev.stillUrl != null || prev.overview != null)) {
                incoming.copy(
                    title = if (!prev.title.startsWith("Episode")) prev.title else incoming.title,
                    stillUrl = prev.stillUrl,
                    overview = prev.overview,
                    runtimeMinutes = prev.runtimeMinutes,
                )
            } else {
                incoming
            }
        }

        // The section scanned last owns a file also reachable from another section.
        val itemIds = mergedItems.mapTo(HashSet()) { it.id }
        val epIds = mergedEps.mapTo(HashSet()) { it.driveFileId }
        val otherItems = snapshot.items.filterNot { it.sectionFolderId == sectionFolderId || it.id in itemIds }
        val otherEps = snapshot.episodes.filterNot { it.sectionFolderId == sectionFolderId || it.driveFileId in epIds }
        val updatedSections = snapshot.sections.map {
            if (it.folderId == sectionFolderId) {
                it.copy(
                    lastScannedAt = scannedAt,
                    changesStartPageToken = changesStartPageToken ?: it.changesStartPageToken,
                )
            } else {
                it
            }
        }

        val (allItems, allEps) = LibraryDedupe.repair(otherItems + mergedItems, otherEps + mergedEps)
        updateSnapshot(snapshot.copy(sections = updatedSections, items = allItems, episodes = allEps))
    }

    private fun updateSnapshot(next: DesktopSnapshot) {
        snapshot = next
        sectionsFlow.value = next.sections
        itemsWithSeasonsFlow.value = buildItemsWithSeasons(next.items, next.episodes)
        progressFlow.value = next.watchProgress.associateBy { it.driveFileId }
        saveToDisk(next)
    }

    private fun buildItemsWithSeasons(
        items: List<MediaItem>,
        episodes: List<EpisodeItem>,
    ): List<MediaItemWithSeasons> {
        val epsByItem = episodes.groupBy { it.mediaItemId }
        return items.sortedBy { it.title.lowercase() }.map { item ->
            val seasons = epsByItem[item.id]
                .orEmpty()
                .groupBy { it.seasonNumber }
                .toSortedMap()
                .map { (seasonNum, seasonEps) ->
                    SeasonGroup(
                        seasonNumber = seasonNum,
                        name = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                        episodes = seasonEps.sortedBy { it.episodeNumber },
                    )
                }
            MediaItemWithSeasons(item = item, seasons = seasons)
        }
    }

    private fun loadFromDisk(): DesktopSnapshot {
        if (!storageFile.exists()) return DesktopSnapshot()
        val loaded = runCatching {
            json.decodeFromString<DesktopSnapshot>(storageFile.readText())
        }.getOrDefault(DesktopSnapshot())
        // Repair duplicates written by older versions (persisted on the next save).
        val (items, eps) = LibraryDedupe.repair(loaded.items, loaded.episodes)
        return loaded.copy(items = items, episodes = eps)
    }

    private fun saveToDisk(data: DesktopSnapshot) {
        runCatching {
            storageFile.parentFile?.mkdirs()
            storageFile.writeText(json.encodeToString(data))
        }
    }
}
