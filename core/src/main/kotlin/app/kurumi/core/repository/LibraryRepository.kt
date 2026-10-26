package app.kurumi.core.repository

import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.metadata.MetadataService
import app.kurumi.core.model.DriveItem
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.SubtitleTrackRef
import app.kurumi.core.parser.FilenameParser
import app.kurumi.core.parser.ParsedMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(
        val sectionName: String,
        val foldersVisited: Int,
        val videosFound: Int,
    ) : ScanState
    data class EnrichingMetadata(
        val currentTitle: String,
        val completed: Int,
        val total: Int,
    ) : ScanState
    data class Error(val message: String) : ScanState
}

/**
 * Coordinates library section management, recursive Drive crawling, filename parsing,
 * sidecar subtitle pairing, metadata enrichment, manual match overrides, and local DB storage.
 */
class LibraryRepository(
    private val drive: DriveApi,
    private val local: LibraryLocalDataSource,
    private val metadata: MetadataService? = null,
    private val defaultRootFolderName: String = "Kurumi",
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val scanMutex = Mutex()
    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    fun observeSections(): Flow<List<LibrarySection>> = local.observeSections()

    fun observeLibrary(sectionFolderId: String? = null): Flow<List<MediaItemWithSeasons>> =
        local.observeItemsWithSeasons(sectionFolderId)

    fun observeItem(itemId: String): Flow<MediaItemWithSeasons?> =
        local.observeItemWithSeasons(itemId)

    suspend fun addOrUpdateSection(folderId: String, name: String, type: MediaType) {
        val existing = local.getSections().find { it.folderId == folderId }
        local.upsertSection(
            LibrarySection(
                folderId = folderId,
                name = name,
                type = type,
                lastScannedAt = existing?.lastScannedAt,
                changesStartPageToken = existing?.changesStartPageToken,
            ),
        )
    }

    suspend fun removeSection(folderId: String) {
        local.removeSection(folderId)
    }

    /**
     * Inspects `My Drive/<defaultRootFolderName>` (e.g. `My Drive/Kurumi`).
     * - If it contains standard subfolders (`Movies`, `TV Shows`, `Anime`, `Cartoons`),
     *   registers each as a typed [LibrarySection].
     * - If it contains videos directly (or no typed subfolders yet), registers `Kurumi`
     *   itself so files placed straight in `G:\My Drive\Kurumi` work out of the box.
     */
    suspend fun ensureDefaultSections(): List<LibrarySection> {
        val current = local.getSections()
        if (current.isNotEmpty()) return current

        val rootFolder = drive.findFolder(defaultRootFolderName, "root") ?: return emptyList()
        val children = drive.listChildren(rootFolder.id)

        val matchedSubfolders = mutableListOf<LibrarySection>()
        for (child in children) {
            if (!child.isFolder) continue
            val inferred = inferMediaTypeFromFolderName(child.name) ?: continue
            val section = LibrarySection(folderId = child.id, name = child.name, type = inferred)
            local.upsertSection(section)
            matchedSubfolders += section
        }

        val hasDirectVideos = children.any { it.isVideo }
        if (matchedSubfolders.isEmpty() || hasDirectVideos) {
            val rootSection = LibrarySection(
                folderId = rootFolder.id,
                name = rootFolder.name,
                type = MediaType.MOVIE,
            )
            local.upsertSection(rootSection)
            matchedSubfolders += rootSection
        }

        return local.getSections()
    }

    /** Scans all configured sections and enriches missing metadata. */
    suspend fun scanAll() {
        scanMutex.withLock {
            try {
                val sections = ensureDefaultSections()
                for (section in sections) {
                    scanSectionInternal(
                        section = section,
                        skipSubfolderIds = sections.map { it.folderId }.toSet() - section.folderId,
                    )
                }
                enrichUnmatchedInternal()
                _scanState.value = ScanState.Idle
            } catch (e: CancellationException) {
                _scanState.value = ScanState.Idle
                throw e
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(DriveErrors.userMessage(t))
            }
        }
    }

    /** Scans a single section by folder ID and enriches missing metadata. */
    suspend fun scanSection(folderId: String) {
        scanMutex.withLock {
            try {
                val allSections = local.getSections()
                val section = allSections.find { it.folderId == folderId } ?: return
                val otherSectionIds = allSections.map { it.folderId }.toSet() - folderId
                scanSectionInternal(section, skipSubfolderIds = otherSectionIds)
                enrichUnmatchedInternal()
                _scanState.value = ScanState.Idle
            } catch (e: CancellationException) {
                _scanState.value = ScanState.Idle
                throw e
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(DriveErrors.userMessage(t))
            }
        }
    }

    /** Enriches any library items that don't have posters/metadata yet without re-crawling Drive. */
    suspend fun enrichUnmatched() {
        scanMutex.withLock {
            try {
                enrichUnmatchedInternal()
                _scanState.value = ScanState.Idle
            } catch (e: CancellationException) {
                _scanState.value = ScanState.Idle
                throw e
            } catch (_: Throwable) {
                _scanState.value = ScanState.Idle
            }
        }
    }

    /** Searches metadata providers for manual "Fix Match". */
    suspend fun searchMetadataForItem(itemId: String, query: String): List<MetadataCandidate> {
        val svc = metadata ?: return emptyList()
        val entry = local.getItemWithSeasons(itemId) ?: return emptyList()
        return svc.searchCandidates(
            query = query,
            year = null,
            type = entry.item.type,
            isSeries = entry.item.isSeries,
        )
    }

    /** Applies a user-chosen metadata candidate to [itemId] and locks the override. */
    suspend fun applyManualMatch(itemId: String, candidate: MetadataCandidate) {
        val svc = metadata ?: return
        val entry = local.getItemWithSeasons(itemId) ?: return
        val fullCandidate = svc.enrichFullDetails(candidate)
        val updatedItem = svc.applyCandidateToItem(entry.item, fullCandidate, lockMatch = true)
        val allEpisodes = entry.seasons.flatMap { it.episodes }
        val updatedEpisodes = svc.enrichEpisodes(fullCandidate, allEpisodes)
        local.updateItemAndEpisodes(updatedItem, updatedEpisodes)
    }

    /** Clears metadata on [itemId] back to its parsed filename and locks it as unmatched. */
    suspend fun clearMatchToFilename(itemId: String) {
        val entry = local.getItemWithSeasons(itemId) ?: return
        val item = entry.item
        val fallbackTitle = item.parsedTitle.ifBlank { item.fileName ?: item.title }
        val cleared = item.copy(
            title = fallbackTitle,
            tmdbId = null,
            anilistId = null,
            posterUrl = null,
            backdropUrl = null,
            overview = null,
            rating = null,
            genres = emptyList(),
            runtimeMinutes = null,
            cast = emptyList(),
            matchLocked = true,
        )
        val resetEpisodes = entry.seasons.flatMap { it.episodes }.map { ep ->
            ep.copy(
                stillUrl = null,
                overview = null,
            )
        }
        local.updateItemAndEpisodes(cleared, resetEpisodes)
    }

    private suspend fun enrichUnmatchedInternal() {
        val svc = metadata ?: return
        val unmatched = local.getUnmatchedItems()
        if (unmatched.isEmpty()) return

        for ((index, entry) in unmatched.withIndex()) {
            _scanState.value = ScanState.EnrichingMetadata(
                currentTitle = entry.item.parsedTitle,
                completed = index + 1,
                total = unmatched.size,
            )
            runCatching {
                val best = svc.findBestMatch(entry.item) ?: return@runCatching
                val updatedItem = svc.applyCandidateToItem(entry.item, best, lockMatch = false)
                val allEpisodes = entry.seasons.flatMap { it.episodes }
                val updatedEpisodes = svc.enrichEpisodes(best, allEpisodes)
                local.updateItemAndEpisodes(updatedItem, updatedEpisodes)
            }
        }
    }

    private suspend fun scanSectionInternal(
        section: LibrarySection,
        skipSubfolderIds: Set<String>,
    ) {
        var foldersVisited = 0
        var videosFound = 0
        val visitedFolderIds = mutableSetOf<String>()
        val discoveredVideos = mutableListOf<DiscoveredVideo>()

        suspend fun crawl(folderId: String, relativePath: List<String>) {
            if (!visitedFolderIds.add(folderId)) return
            foldersVisited++
            _scanState.value = ScanState.Scanning(
                sectionName = section.name,
                foldersVisited = foldersVisited,
                videosFound = videosFound,
            )

            val children = drive.listChildren(folderId)
            val subtitlesInFolder = children.filter { it.isSubtitle }

            for (child in children) {
                when {
                    child.isFolder -> {
                        if (child.id !in skipSubfolderIds) {
                            crawl(child.id, relativePath + child.name)
                        }
                    }
                    child.isVideo -> {
                        videosFound++
                        _scanState.value = ScanState.Scanning(
                            sectionName = section.name,
                            foldersVisited = foldersVisited,
                            videosFound = videosFound,
                        )
                        val matchingSubs = matchSidecarSubtitles(child.name, subtitlesInFolder)
                        val parsed = FilenameParser.parse(
                            fileName = child.name,
                            folderPath = relativePath,
                            sectionType = section.type,
                        )
                        discoveredVideos += DiscoveredVideo(
                            driveItem = child,
                            parsed = parsed,
                            subtitles = matchingSubs,
                        )
                    }
                }
            }
        }

        crawl(section.folderId, emptyList())

        val now = clock()
        val (items, episodes) = buildLibraryEntities(section, discoveredVideos, now)
        local.replaceSectionContent(
            sectionFolderId = section.folderId,
            items = items,
            episodes = episodes,
            scannedAt = now,
        )
    }

    private data class DiscoveredVideo(
        val driveItem: DriveItem,
        val parsed: ParsedMedia,
        val subtitles: List<SubtitleTrackRef>,
    )

    private fun buildLibraryEntities(
        section: LibrarySection,
        videos: List<DiscoveredVideo>,
        now: Long,
    ): Pair<List<MediaItem>, List<EpisodeItem>> {
        val items = mutableListOf<MediaItem>()
        val episodes = mutableListOf<EpisodeItem>()

        val (episodicVideos, movieVideos) = videos.partition { it.parsed.isEpisodic }

        // 1. Standalone movies
        for (video in movieVideos) {
            val f = video.driveItem
            val p = video.parsed
            items += MediaItem(
                id = "movie:${f.id}",
                sectionFolderId = section.folderId,
                type = section.type,
                isSeries = false,
                title = p.title,
                parsedTitle = p.title,
                year = p.year,
                driveFileId = f.id,
                fileName = f.name,
                fileSize = f.size,
                modifiedTime = f.modifiedTime,
                resolution = p.resolution,
                releaseGroup = p.releaseGroup,
                sidecarSubtitles = video.subtitles,
                addedAt = now,
            )
        }

        // 2. Episodic shows grouped by normalized series key
        val groupedByShow = episodicVideos.groupBy { it.parsed.seriesKey }
        for ((seriesKey, showVideos) in groupedByShow) {
            val representative = showVideos.first().parsed
            val showYear = showVideos.firstNotNullOfOrNull { it.parsed.year }
            val seriesId = "series:${section.folderId}:$seriesKey"
            val effectiveType = if (section.type == MediaType.MOVIE) MediaType.TV_SHOW else section.type

            items += MediaItem(
                id = seriesId,
                sectionFolderId = section.folderId,
                type = effectiveType,
                isSeries = true,
                title = representative.title,
                parsedTitle = representative.title,
                year = showYear,
                resolution = showVideos.firstNotNullOfOrNull { it.parsed.resolution },
                releaseGroup = showVideos.firstNotNullOfOrNull { it.parsed.releaseGroup },
                addedAt = now,
            )

            for (video in showVideos) {
                val f = video.driveItem
                val p = video.parsed
                val seasonNum = p.season ?: 1
                val epNum = p.episode ?: 1
                val defaultEpTitle = if (p.endEpisode != null) {
                    "Episodes $epNum–${p.endEpisode}"
                } else {
                    "Episode $epNum"
                }
                episodes += EpisodeItem(
                    driveFileId = f.id,
                    mediaItemId = seriesId,
                    sectionFolderId = section.folderId,
                    seasonNumber = seasonNum,
                    episodeNumber = epNum,
                    endEpisodeNumber = p.endEpisode,
                    absoluteEpisodeNumber = p.absoluteEpisode,
                    title = p.episodeTitle ?: defaultEpTitle,
                    fileName = f.name,
                    fileSize = f.size,
                    modifiedTime = f.modifiedTime,
                    resolution = p.resolution,
                    releaseGroup = p.releaseGroup,
                    sidecarSubtitles = video.subtitles,
                )
            }
        }

        return items.sortedBy { it.title.lowercase() } to episodes
    }

    companion object {
        fun inferMediaTypeFromFolderName(name: String): MediaType? = when (name.trim().lowercase()) {
            "movies", "movie", "films", "film" -> MediaType.MOVIE
            "tv shows", "tv show", "tv", "series", "shows", "show" -> MediaType.TV_SHOW
            "anime", "animes" -> MediaType.ANIME
            "cartoons", "cartoon", "animation", "animated" -> MediaType.CARTOON
            else -> null
        }

        fun matchSidecarSubtitles(videoFileName: String, subtitlesInFolder: List<DriveItem>): List<SubtitleTrackRef> {
            if (subtitlesInFolder.isEmpty()) return emptyList()
            val stem = FilenameParser.stripVideoExtension(videoFileName).lowercase()
            return subtitlesInFolder.mapNotNull { sub ->
                val subNoExt = sub.name.substringBeforeLast('.')
                val subLower = subNoExt.lowercase()
                if (subLower == stem || subLower.startsWith("$stem.")) {
                    val lang = subNoExt.substring(stem.length).trim('.').takeIf { it.isNotEmpty() }
                    SubtitleTrackRef(driveFileId = sub.id, fileName = sub.name, language = lang)
                } else {
                    null
                }
            }
        }
    }
}
