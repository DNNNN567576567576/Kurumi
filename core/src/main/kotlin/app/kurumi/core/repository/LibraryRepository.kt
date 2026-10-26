package app.kurumi.core.repository

import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveErrors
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
    data class Error(val message: String) : ScanState
}

/**
 * Coordinates library section management, recursive Drive crawling, filename parsing,
 * sidecar subtitle pairing, and local DB storage.
 */
class LibraryRepository(
    private val drive: DriveApi,
    private val local: LibraryLocalDataSource,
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

    /** Scans all configured sections (auto-discovering `My Drive/Kurumi` first if none exist). */
    suspend fun scanAll() {
        scanMutex.withLock {
            try {
                val sections = ensureDefaultSections()
                for (section in sections) {
                    scanSectionInternal(section, skipSubfolderIds = sections.map { it.folderId }.toSet() - section.folderId)
                }
                _scanState.value = ScanState.Idle
            } catch (e: CancellationException) {
                _scanState.value = ScanState.Idle
                throw e
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(DriveErrors.userMessage(t))
            }
        }
    }

    /** Scans a single section by folder ID. */
    suspend fun scanSection(folderId: String) {
        scanMutex.withLock {
            try {
                val allSections = local.getSections()
                val section = allSections.find { it.folderId == folderId } ?: return
                val otherSectionIds = allSections.map { it.folderId }.toSet() - folderId
                scanSectionInternal(section, skipSubfolderIds = otherSectionIds)
                _scanState.value = ScanState.Idle
            } catch (e: CancellationException) {
                _scanState.value = ScanState.Idle
                throw e
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(DriveErrors.userMessage(t))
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
                        // If a child folder is already registered as its own dedicated LibrarySection,
                        // don't double-scan it under the parent root section.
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

        /**
         * Matches `.srt/.ass/.ssa/.vtt` files in the same folder whose name matches the video stem.
         * E.g. `Movie.2019.mkv` matches `Movie.2019.srt` and `Movie.2019.en.srt`.
         */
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
