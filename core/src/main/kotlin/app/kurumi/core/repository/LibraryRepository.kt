package app.kurumi.core.repository

import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.metadata.MetadataService
import app.kurumi.core.model.ContinueWatchingEntry
import app.kurumi.core.model.DriveItem
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.PlaybackContext
import app.kurumi.core.model.SubtitleTrackRef
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.parser.FilenameParser
import app.kurumi.core.parser.ParsedMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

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
 * Coordinates library section management, recursive Drive crawling, incremental Changes API
 * updates, filename parsing, sidecar subtitle pairing, metadata enrichment, manual match overrides,
 * and watch progress tracking.
 */
class LibraryRepository(
    private val drive: DriveApi,
    private val local: LibraryLocalDataSource,
    private val metadata: MetadataService? = null,
    private val defaultRootFolderName: String = "Kurumi",
    private val clock: () -> Long = System::currentTimeMillis,
    private val scanHints: ScanHints = ScanHints(),
) {
    private val scanMutex = Mutex()
    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    fun observeSections(): Flow<List<LibrarySection>> = local.observeSections()

    fun observeLibrary(sectionFolderId: String? = null): Flow<List<MediaItemWithSeasons>> =
        local.observeItemsWithSeasons(sectionFolderId)

    fun observeItem(itemId: String): Flow<MediaItemWithSeasons?> =
        local.observeItemWithSeasons(itemId)

    /** Live progress only; unwatched tombstones are hidden. */
    fun observeWatchProgress(): Flow<Map<String, WatchProgress>> =
        local.observeWatchProgress().map { all -> all.filterValues { !it.removed } }

    /** Every progress row including tombstones, for sync. */
    fun observeAllWatchProgress(): Flow<Map<String, WatchProgress>> = local.observeWatchProgress()

    /** Writes progress merged by sync (tombstones included) in one batch so observers update once. */
    suspend fun applySyncedProgress(progress: List<WatchProgress>) {
        if (progress.isNotEmpty()) local.upsertWatchProgress(progress)
    }

    /**
     * Observes the ordered "Continue Watching" row:
     * includes in-progress movies and the most recently watched episode of each series
     * (either in-progress, or the next episode if the last watched episode was completed!).
     */
    fun observeContinueWatching(): Flow<List<ContinueWatchingEntry>> =
        combine(local.observeItemsWithSeasons(null), observeWatchProgress()) { allItems, progressMap ->
            val entries = mutableListOf<Pair<Long, ContinueWatchingEntry>>()
            for (entry in allItems) {
                val item = entry.item
                if (!item.isSeries) {
                    val fileId = item.driveFileId ?: continue
                    val prog = progressMap[fileId] ?: continue
                    if (!prog.completed && prog.positionMs > 15_000L) {
                        entries += prog.updatedAt to ContinueWatchingEntry(item = item, episode = null, progress = prog)
                    }
                } else {
                    val eps = entry.allEpisodes
                    val watchedEps = eps.mapNotNull { ep -> progressMap[ep.driveFileId]?.let { ep to it } }
                    if (watchedEps.isEmpty()) continue
                    val (latestEp, latestProg) = watchedEps.maxBy { it.second.updatedAt }
                    if (!latestProg.completed && latestProg.positionMs > 15_000L) {
                        entries += latestProg.updatedAt to ContinueWatchingEntry(
                            item = item,
                            episode = latestEp,
                            progress = latestProg,
                        )
                    } else if (latestProg.completed) {
                        // Offer the very next episode in the series as "Up Next" in Continue Watching!
                        val idx = eps.indexOfFirst { it.driveFileId == latestEp.driveFileId }
                        val nextEp = eps.getOrNull(idx + 1)
                        val nextProg = nextEp?.let { progressMap[it.driveFileId] }
                        if (nextEp != null && nextProg?.completed != true) {
                            entries += latestProg.updatedAt to ContinueWatchingEntry(
                                item = item,
                                episode = nextEp,
                                progress = nextProg ?: WatchProgress(
                                    driveFileId = nextEp.driveFileId,
                                    mediaItemId = item.id,
                                    positionMs = 0L,
                                    durationMs = 0L,
                                    completed = false,
                                    updatedAt = latestProg.updatedAt,
                                ),
                            )
                        }
                    }
                }
            }
            entries.sortedByDescending { it.first }.map { it.second }
        }

    suspend fun addOrUpdateSection(folderId: String, name: String, type: MediaType) {
        var existing = local.getSections().find { it.folderId == folderId }
        if (existing != null && existing.type != type) {
            // Re-typed section: drop items scanned under the old type; the next scan rebuilds them.
            local.removeSection(folderId)
            existing = null
        }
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

    /**
     * Incremental sync using the Drive Changes API (`changes.list`) when sections already
     * have a `changesStartPageToken`, falling back to a full crawl for new sections or
     * when Drive reports file changes.
     */
    suspend fun syncIncremental() {
        scanMutex.withLock {
            try {
                val sections = ensureDefaultSections()
                if (sections.isEmpty()) return

                val allSectionIds = sections.map { it.folderId }.toSet()
                val token = sections.firstNotNullOfOrNull { it.changesStartPageToken }
                val allScannedOnce = sections.all { it.lastScannedAt != null && it.changesStartPageToken != null }

                if (allScannedOnce && token != null && sections.all { it.changesStartPageToken == token }) {
                    val changes = try {
                        drive.listChanges(token)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (changes != null) {
                        for (section in sections) {
                            val affected = scanHints.affected(section, changes)
                            if (affected) {
                                scanSectionInternal(section, allSectionIds - section.folderId, changes.newStartPageToken)
                            } else if (token != changes.newStartPageToken) {
                                local.updateSectionChangesToken(section.folderId, changes.newStartPageToken, requireNotNull(section.lastScannedAt))
                            }
                        }
                        enrichUnmatchedInternal()
                        _scanState.value = ScanState.Idle
                        return
                    }
                }

                val newStartToken = runCatching { drive.getChangesStartPageToken() }.getOrNull()
                for (section in sections) {
                    scanSectionInternal(
                        section = section,
                        skipSubfolderIds = allSectionIds - section.folderId,
                        changesStartPageToken = newStartToken,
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

    /** Forces a full recursive crawl of all configured sections and enriches missing metadata. */
    suspend fun scanAll() {
        scanMutex.withLock {
            try {
                val sections = ensureDefaultSections()
                val newStartToken = runCatching { drive.getChangesStartPageToken() }.getOrNull()
                for (section in sections) {
                    scanSectionInternal(
                        section = section,
                        skipSubfolderIds = sections.map { it.folderId }.toSet() - section.folderId,
                        changesStartPageToken = newStartToken,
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
                val newStartToken = runCatching { drive.getChangesStartPageToken() }.getOrNull()
                scanSectionInternal(section, skipSubfolderIds = otherSectionIds, changesStartPageToken = newStartToken)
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

    /** Applies the metadata already fetched for a selected catalog title. */
    suspend fun applyCatalogMatch(itemId: String, candidate: MetadataCandidate) = scanMutex.withLock {
        val entry = requireNotNull(local.getItemWithSeasons(itemId))
        val updated = requireNotNull(metadata).applyCandidateToItem(entry.item, candidate, lockMatch = true)
        local.updateItemAndEpisodes(updated, entry.allEpisodes)
    }

    private val castBackfillTried = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** One-time (per process) fill of missing cast photos for an already-matched item. */
    suspend fun backfillCastPhotos(itemId: String) {
        val svc = metadata ?: return
        if (!castBackfillTried.add(itemId)) return
        try {
            val entry = local.getItemWithSeasons(itemId) ?: return
            val cast = entry.item.cast
            if (cast.isEmpty() || cast.any { it.photoUrl != null }) return
            val withPhotos = svc.withCastPhotos(cast)
            if (withPhotos.none { it.photoUrl != null }) return
            local.updateItemAndEpisodes(entry.item.copy(cast = withPhotos), entry.allEpisodes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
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

    /** Resolves resume position, sidecar subtitles, and next episode for [driveFileId]. */
    suspend fun getPlaybackContext(driveFileId: String, fallbackTitle: String): PlaybackContext {
        val entry = local.findItemByDriveFileId(driveFileId)
        val existingProgress = local.getWatchProgress(driveFileId)?.takeUnless { it.removed }
        val resumePos = if (existingProgress != null && !existingProgress.completed) {
            existingProgress.positionMs
        } else {
            0L
        }

        if (entry == null) {
            return PlaybackContext(
                driveFileId = driveFileId,
                mediaItemId = "movie:$driveFileId",
                displayTitle = fallbackTitle,
                resumePositionMs = resumePos,
                sidecarSubtitles = emptyList(),
                nextEpisode = null,
                nextEpisodeDisplayTitle = null,
            )
        }

        val item = entry.item
        if (!item.isSeries) {
            val title = buildString {
                append(item.title)
                item.year?.let { append(" ($it)") }
            }
            return PlaybackContext(
                driveFileId = driveFileId,
                mediaItemId = item.id,
                displayTitle = title.ifBlank { fallbackTitle },
                resumePositionMs = resumePos,
                sidecarSubtitles = item.sidecarSubtitles,
                nextEpisode = null,
                nextEpisodeDisplayTitle = null,
            )
        }

        val allEps = entry.allEpisodes
        val idx = allEps.indexOfFirst { it.driveFileId == driveFileId }
        val currentEp = allEps.getOrNull(idx)
        val nextEp = if (idx >= 0) allEps.getOrNull(idx + 1) else null

        val epTitle = if (currentEp != null) {
            "${item.title} · S%02dE%02d · %s".format(
                Locale.US,
                currentEp.seasonNumber,
                currentEp.episodeNumber,
                currentEp.title,
            )
        } else {
            fallbackTitle
        }

        val nextTitle = nextEp?.let {
            "${item.title} · S%02dE%02d · %s".format(
                Locale.US,
                it.seasonNumber,
                it.episodeNumber,
                it.title,
            )
        }

        return PlaybackContext(
            driveFileId = driveFileId,
            mediaItemId = item.id,
            displayTitle = epTitle,
            resumePositionMs = resumePos,
            sidecarSubtitles = currentEp?.sidecarSubtitles.orEmpty(),
            nextEpisode = nextEp,
            nextEpisodeDisplayTitle = nextTitle,
        )
    }

    /** Saves playback progress (called every 10s during playback and on pause/stop). */
    suspend fun saveWatchProgress(
        driveFileId: String,
        mediaItemId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        if (durationMs <= 0L && positionMs <= 0L) return
        val completed = durationMs > 0L && positionMs.toDouble() / durationMs.toDouble() >= COMPLETED_THRESHOLD
        local.upsertWatchProgress(
            WatchProgress(
                driveFileId = driveFileId,
                mediaItemId = mediaItemId,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                completed = completed,
                updatedAt = clock(),
            ),
        )
    }

    /**
     * Hides an entry from Continue Watching without touching watched marks: rewrites only that
     * file's progress as position 0 / not completed, newest, which the row computation skips.
     */
    suspend fun removeFromContinueWatching(entry: ContinueWatchingEntry) {
        local.upsertWatchProgress(entry.progress.copy(positionMs = 0L, completed = false, updatedAt = clock()))
    }

    /** Marks a movie or an entire series (or single episode) watched or unwatched. */
    suspend fun setItemWatched(itemId: String, watched: Boolean) {
        if (!watched) {
            // tombstone instead of delete so the unwatch syncs to other devices
            val now = clock()
            local.upsertWatchProgress(
                local.observeWatchProgress().first().values
                    .filter { it.mediaItemId == itemId && !it.removed }
                    .map { it.copy(removed = true, updatedAt = now) },
            )
            return
        }
        val entry = local.getItemWithSeasons(itemId) ?: return
        val now = clock()
        if (!entry.item.isSeries) {
            val fileId = entry.item.driveFileId ?: return
            local.upsertWatchProgress(
                WatchProgress(
                    driveFileId = fileId,
                    mediaItemId = itemId,
                    positionMs = 100_000L,
                    durationMs = 100_000L,
                    completed = true,
                    updatedAt = now,
                ),
            )
        } else {
            for (ep in entry.allEpisodes) {
                local.upsertWatchProgress(
                    WatchProgress(
                        driveFileId = ep.driveFileId,
                        mediaItemId = itemId,
                        positionMs = 100_000L,
                        durationMs = 100_000L,
                        completed = true,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    suspend fun setEpisodeWatched(ep: EpisodeItem, watched: Boolean) {
        val now = clock()
        local.upsertWatchProgress(
            WatchProgress(
                driveFileId = ep.driveFileId,
                mediaItemId = ep.mediaItemId,
                positionMs = if (watched) 100_000L else 0L,
                durationMs = if (watched) 100_000L else 0L,
                completed = watched,
                updatedAt = now,
            ),
        )
    }

    private suspend fun enrichUnmatchedInternal() {
        val svc = metadata ?: return
        val now = clock()
        val misses = scanHints.recentMisses(now).toMutableMap()
        val unmatched = local.getUnmatchedItems().filter { it.item.id !in misses }
        if (unmatched.isEmpty()) return

        for ((index, entry) in unmatched.withIndex()) {
            _scanState.value = ScanState.EnrichingMetadata(
                currentTitle = entry.item.parsedTitle,
                completed = index + 1,
                total = unmatched.size,
            )
            runCatching {
                val best = svc.findBestMatch(entry.item)
                if (best == null) {
                    misses[entry.item.id] = now
                    return@runCatching
                }
                val updatedItem = svc.applyCandidateToItem(entry.item, best, lockMatch = false)
                val allEpisodes = entry.seasons.flatMap { it.episodes }
                val updatedEpisodes = svc.enrichEpisodes(best, allEpisodes)
                local.updateItemAndEpisodes(updatedItem, updatedEpisodes)
                if (updatedItem.posterUrl == null) misses[entry.item.id] = now
            }.onFailure {
                if (it is CancellationException) throw it
                misses[entry.item.id] = now
            }
        }
        scanHints.saveMisses(misses)
    }

    private suspend fun scanSectionInternal(
        section: LibrarySection,
        skipSubfolderIds: Set<String>,
        changesStartPageToken: String? = null,
    ) {
        var foldersVisited = 0
        var videosFound = 0
        val visitedFolderIds = mutableSetOf<String>()
        val memberIds = mutableSetOf(section.folderId)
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
                memberIds += child.id
                child.viaShortcutId?.let(memberIds::add)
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
            changesStartPageToken = changesStartPageToken,
        )
        if (metadata != null && section.lastScannedAt != null && !scanHints.hasCurrentMembership(section)) {
            // Match from the scanned filenames, never the year supplied by an earlier provider.
            for (raw in items) {
                val entry = local.getItemWithSeasons(raw.id) ?: continue
                if (entry.item.matchLocked || entry.item.posterUrl == null) continue
                val match = metadata.findExactImdb(raw) ?: continue
                val updated = metadata.applyCandidateToItem(entry.item, match, lockMatch = false)
                local.updateItemAndEpisodes(updated, entry.allEpisodes)
            }
        }
        scanHints.record(section.folderId, now, memberIds)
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
        // A year-less video (e.g. "Ted.2x01..." in a season folder with no year) joins the sole
        // year-tagged group of the same title; with several different years it stays separate.
        val yearsByTitle = episodicVideos.mapNotNull { v -> v.parsed.year?.let { v.parsed.seriesKey.substringBefore(':') to it } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.distinct() }
        val groupedByShow = episodicVideos.groupBy { v ->
            val p = v.parsed
            val soleYear = if (p.year == null) yearsByTitle[p.seriesKey]?.singleOrNull() else null
            if (soleYear != null) "${p.seriesKey}:$soleYear" else p.seriesKey
        }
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
        private const val COMPLETED_THRESHOLD = 0.92

        fun inferMediaTypeFromFolderName(name: String): MediaType? = when (name.trim().lowercase()) {
            "movies", "movie", "films", "film" -> MediaType.MOVIE
            "tv shows", "tv show", "tv", "series", "shows", "show",
            "anime", "animes", "cartoons", "cartoon", "animation", "animated" -> MediaType.TV_SHOW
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
