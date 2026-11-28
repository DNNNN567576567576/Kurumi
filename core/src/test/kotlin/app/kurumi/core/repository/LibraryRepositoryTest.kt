package app.kurumi.core.repository

import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.FakeTokenProvider
import app.kurumi.core.drive.RetryPolicy
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.SeasonGroup
import app.kurumi.core.model.WatchProgress
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class FakeLibraryLocalDataSource : LibraryLocalDataSource {
    private val sectionsFlow = MutableStateFlow<List<LibrarySection>>(emptyList())
    private val itemsBySection = mutableMapOf<String, List<MediaItem>>()
    private val episodesBySection = mutableMapOf<String, List<EpisodeItem>>()
    private val itemsFlow = MutableStateFlow<List<MediaItemWithSeasons>>(emptyList())
    private val progressFlow = MutableStateFlow<Map<String, WatchProgress>>(emptyMap())

    override fun observeSections(): Flow<List<LibrarySection>> = sectionsFlow

    override fun observeItemsWithSeasons(sectionFolderId: String?): Flow<List<MediaItemWithSeasons>> =
        itemsFlow.map { list ->
            if (sectionFolderId == null) list else list.filter { it.item.sectionFolderId == sectionFolderId }
        }

    override fun observeItemWithSeasons(itemId: String): Flow<MediaItemWithSeasons?> =
        itemsFlow.map { list -> list.find { it.item.id == itemId } }

    override fun observeWatchProgress(): Flow<Map<String, WatchProgress>> = progressFlow

    override suspend fun getSections(): List<LibrarySection> = sectionsFlow.value

    override suspend fun upsertSection(section: LibrarySection) {
        val current = sectionsFlow.value.toMutableList()
        val idx = current.indexOfFirst { it.folderId == section.folderId }
        if (idx >= 0) current[idx] = section else current += section
        sectionsFlow.value = current
    }

    override suspend fun updateSectionChangesToken(folderId: String, changesToken: String?, scannedAt: Long) {
        sectionsFlow.value = sectionsFlow.value.map {
            if (it.folderId == folderId) it.copy(changesStartPageToken = changesToken, lastScannedAt = scannedAt) else it
        }
    }

    override suspend fun removeSection(folderId: String) {
        sectionsFlow.value = sectionsFlow.value.filterNot { it.folderId == folderId }
        itemsBySection.remove(folderId)
        episodesBySection.remove(folderId)
        rebuild()
    }

    override suspend fun getItemWithSeasons(itemId: String): MediaItemWithSeasons? =
        itemsFlow.value.find { it.item.id == itemId }

    override suspend fun findItemByDriveFileId(driveFileId: String): MediaItemWithSeasons? {
        itemsFlow.value.find { it.item.driveFileId == driveFileId }?.let { return it }
        for (entry in itemsFlow.value) {
            val ep = entry.seasons.flatMap { it.episodes }.find { it.driveFileId == driveFileId }
            if (ep != null) return entry
        }
        return null
    }

    override suspend fun getUnmatchedItems(): List<MediaItemWithSeasons> =
        itemsFlow.value.filter { it.item.posterUrl == null && !it.item.matchLocked }

    override suspend fun updateItemAndEpisodes(item: MediaItem, episodes: List<EpisodeItem>) {
        val secId = item.sectionFolderId
        itemsBySection[secId] = itemsBySection[secId].orEmpty().map { if (it.id == item.id) item else it }
        val otherEps = episodesBySection[secId].orEmpty().filterNot { it.mediaItemId == item.id }
        episodesBySection[secId] = otherEps + episodes
        rebuild()
    }

    override suspend fun replaceSectionContent(
        sectionFolderId: String,
        items: List<MediaItem>,
        episodes: List<EpisodeItem>,
        scannedAt: Long,
        changesStartPageToken: String?,
    ) {
        itemsBySection[sectionFolderId] = items
        episodesBySection[sectionFolderId] = episodes
        sectionsFlow.value = sectionsFlow.value.map {
            if (it.folderId == sectionFolderId) {
                it.copy(
                    lastScannedAt = scannedAt,
                    changesStartPageToken = changesStartPageToken ?: it.changesStartPageToken,
                )
            } else {
                it
            }
        }
        rebuild()
    }

    override suspend fun getWatchProgress(driveFileId: String): WatchProgress? =
        progressFlow.value[driveFileId]

    override suspend fun upsertWatchProgress(progress: WatchProgress) {
        progressFlow.value = progressFlow.value + (progress.driveFileId to progress)
    }


    private fun rebuild() {
        val allItems = itemsBySection.values.flatten()
        val allEpisodes = episodesBySection.values.flatten().groupBy { it.mediaItemId }
        itemsFlow.value = allItems.map { item ->
            val eps = allEpisodes[item.id].orEmpty()
            val seasons = eps.groupBy { it.seasonNumber }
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
}

class LibraryRepositoryTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun `upgrade indexes unchanged sections then an episode change only crawls TV`() = runTest {
        val crawled = mutableListOf<String>()
        var added = false
        val engine = MockEngine { request ->
            val query = request.url.parameters["q"].orEmpty()
            val body = if (request.url.encodedPath.endsWith("/changes")) {
                if (added) """{"newStartPageToken":"next","changes":[{"fileId":"episode","file":{"id":"episode","name":"Bear.S01E01.mkv","mimeType":"video/mp4","parents":["tv"]}}]}"""
                else """{"newStartPageToken":"ready","changes":[]}"""
            } else {
                crawled += query.substringAfter("'").substringBefore("'")
                if (added && "'tv'" in query) """{"files":[{"id":"episode","name":"Bear.S01E01.mkv","mimeType":"video/mp4"}]}"""
                else """{"files":[]}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders)
        }
        val local = FakeLibraryLocalDataSource()
        local.upsertSection(LibrarySection("movies", "Movies", MediaType.MOVIE, 1, "start"))
        local.upsertSection(LibrarySection("tv", "TV", MediaType.TV_SHOW, 1, "start"))
        val drive = DriveApi(HttpClient(engine), DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}))
        val repo = LibraryRepository(drive, local)
        repo.syncIncremental()
        assertEquals(setOf("movies", "tv"), crawled.toSet())
        crawled.clear()
        repo.syncIncremental()
        assertTrue(crawled.isEmpty())
        added = true
        repo.syncIncremental()
        assertEquals(listOf("tv"), crawled)
        assertEquals("episode", repo.observeLibrary().first().single().allEpisodes.single().driveFileId)
    }

    @Test
    fun `scanAll auto-discovers Kurumi sections, crawls nested folders, groups seasons, and pairs subtitles`() = runTest {
        val engine = MockEngine { request ->
            val q = request.url.parameters["q"].orEmpty()
            val body = when {
                q.contains("name = 'Kurumi'") -> """{"files":[
                    {"id":"kurumi-root","name":"Kurumi","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'kurumi-root' in parents") -> """{"files":[
                    {"id":"sec-movies","name":"Movies","mimeType":"application/vnd.google-apps.folder"},
                    {"id":"sec-anime","name":"Anime","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'sec-movies' in parents") -> """{"files":[
                    {"id":"mov-1","name":"Inception.2010.1080p.BluRay.x265-GRP.mkv","mimeType":"video/x-matroska","size":"4000000"},
                    {"id":"sub-1","name":"Inception.2010.1080p.BluRay.x265-GRP.en.srt","mimeType":"application/x-subrip"}
                ]}"""
                q.startsWith("'sec-anime' in parents") -> """{"files":[
                    {"id":"show-frieren","name":"Sousou no Frieren","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'show-frieren' in parents") -> """{"files":[
                    {"id":"ep-1","name":"[SubsPlease] Sousou no Frieren - 01 (1080p) [A1B2C3D4].mkv","mimeType":"video/x-matroska"},
                    {"id":"ep-2","name":"[SubsPlease] Sousou no Frieren - 02 (1080p) [B2C3D4E5].mkv","mimeType":"video/x-matroska"}
                ]}"""
                else -> """{"files":[]}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders)
        }

        val drive = DriveApi(
            HttpClient(engine),
            DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}),
        )
        val local = FakeLibraryLocalDataSource()
        val repo = LibraryRepository(drive = drive, local = local, defaultRootFolderName = "Kurumi", clock = { 12345L })

        repo.scanAll()

        val sections = repo.observeSections().first()
        assertEquals(2, sections.size)
        assertEquals(setOf(MediaType.MOVIE, MediaType.TV_SHOW), sections.map { it.type }.toSet())

        val allItems = repo.observeLibrary().first()
        assertEquals(2, allItems.size)

        val movie = allItems.first { !it.item.isSeries }
        assertEquals("Inception", movie.item.title)
        assertEquals(2010, movie.item.year)
        assertEquals(1, movie.item.sidecarSubtitles.size)
        assertEquals("en", movie.item.sidecarSubtitles.first().language)

        val anime = allItems.first { it.item.isSeries }
        assertEquals("Sousou no Frieren", anime.item.title)
        assertEquals(1, anime.seasonCount)
        assertEquals(2, anime.episodeCount)
        assertEquals(listOf(1, 2), anime.seasons.first().episodes.map { it.episodeNumber })
    }

    @Test
    fun `changing a section type drops items scanned under the old type`() = runTest {
        val local = FakeLibraryLocalDataSource()
        local.upsertSection(LibrarySection("f", "F", MediaType.MOVIE))
        local.replaceSectionContent("f", listOf(MediaItem("movie:x", "f", MediaType.MOVIE, false, "X", "X")), emptyList(), 1L)
        val drive = DriveApi(HttpClient(MockEngine { respond("{}", HttpStatusCode.OK) }), DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}))
        val repo = LibraryRepository(drive, local)
        repo.addOrUpdateSection("f", "F", MediaType.TV_SHOW)
        assertTrue(repo.observeLibrary().first().isEmpty())
        assertEquals(MediaType.TV_SHOW, repo.observeSections().first().single().type)
    }

    @Test
    fun `direct videos in Kurumi root are scanned when no typed subfolders exist`() = runTest {
        val engine = MockEngine { request ->
            val q = request.url.parameters["q"].orEmpty()
            val body = when {
                q.contains("name = 'Kurumi'") -> """{"files":[
                    {"id":"kurumi-root","name":"Kurumi","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'kurumi-root' in parents") -> """{"files":[
                    {"id":"direct-1","name":"1917.2019.1080p.WEBRip.x264-RARBG.mp4","mimeType":"video/mp4","size":"2500000"}
                ]}"""
                else -> """{"files":[]}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders)
        }

        val drive = DriveApi(
            HttpClient(engine),
            DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}),
        )
        val local = FakeLibraryLocalDataSource()
        val repo = LibraryRepository(drive = drive, local = local, defaultRootFolderName = "Kurumi")

        repo.scanAll()

        val items = repo.observeLibrary().first()
        assertEquals(1, items.size)
        assertTrue(!items.first().item.isSeries)
        assertEquals("1917", items.first().item.title)
        assertEquals(2019, items.first().item.year)
    }

    @Test
    fun `watch progress tracks continue watching and resolves next episode playback context`() = runTest {
        val engine = MockEngine { request ->
            val q = request.url.parameters["q"].orEmpty()
            val body = when {
                request.url.encodedPath.endsWith("/changes/startPageToken") -> """{"startPageToken":"tok-100"}"""
                q.contains("name = 'Kurumi'") -> """{"files":[
                    {"id":"kurumi-root","name":"Kurumi","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'kurumi-root' in parents") -> """{"files":[
                    {"id":"sec-anime","name":"Anime","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'sec-anime' in parents") -> """{"files":[
                    {"id":"show-frieren","name":"Sousou no Frieren","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'show-frieren' in parents") -> """{"files":[
                    {"id":"ep-1","name":"[SubsPlease] Sousou no Frieren - 01 (1080p) [A1B2C3D4].mkv","mimeType":"video/x-matroska"},
                    {"id":"ep-2","name":"[SubsPlease] Sousou no Frieren - 02 (1080p) [B2C3D4E5].mkv","mimeType":"video/x-matroska"}
                ]}"""
                else -> """{"files":[]}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders)
        }

        val drive = DriveApi(
            HttpClient(engine),
            DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}),
        )
        val local = FakeLibraryLocalDataSource()
        val repo = LibraryRepository(drive = drive, local = local, defaultRootFolderName = "Kurumi", clock = { 50000L })

        repo.scanAll()

        val showId = repo.observeLibrary().first().first().item.id

        // Save in-progress watch on episode 1 (40% complete)
        repo.saveWatchProgress(driveFileId = "ep-1", mediaItemId = showId, positionMs = 400_000L, durationMs = 1_000_000L)

        val cwInProgress = repo.observeContinueWatching().first()
        assertEquals(1, cwInProgress.size)
        assertEquals("ep-1", cwInProgress.first().playFileId)
        assertEquals(0.4f, cwInProgress.first().progress.fraction, 0.01f)

        val ctx1 = repo.getPlaybackContext("ep-1", "Fallback")
        assertEquals(400_000L, ctx1.resumePositionMs)
        assertEquals("ep-2", ctx1.nextEpisode?.driveFileId)

        // Complete episode 1 (95% complete -> auto-promotes ep-2 in Continue Watching)
        repo.saveWatchProgress(driveFileId = "ep-1", mediaItemId = showId, positionMs = 950_000L, durationMs = 1_000_000L)
        val cwNextUp = repo.observeContinueWatching().first()
        assertEquals(1, cwNextUp.size)
        assertEquals("ep-2", cwNextUp.first().playFileId)
        assertEquals(0f, cwNextUp.first().progress.fraction, 0.01f)

        // Unwatch keeps a tombstone (for sync) that every UI read hides
        repo.saveWatchProgress(driveFileId = "ep-2", mediaItemId = showId, positionMs = 300_000L, durationMs = 1_000_000L)
        repo.setItemWatched(showId, watched = false)
        assertTrue(repo.observeWatchProgress().first().isEmpty())
        assertTrue(repo.observeContinueWatching().first().isEmpty())
        assertEquals(0L, repo.getPlaybackContext("ep-2", "Fallback").resumePositionMs)
        val all = repo.observeAllWatchProgress().first()
        assertEquals(setOf("ep-1", "ep-2"), all.keys)
        assertTrue(all.values.all { it.removed && it.updatedAt == 50000L })

        // Watching again revives the entry
        repo.saveWatchProgress(driveFileId = "ep-2", mediaItemId = showId, positionMs = 300_000L, durationMs = 1_000_000L)
        assertEquals(setOf("ep-2"), repo.observeWatchProgress().first().keys)
    }

    @Test
    fun `seasons of one show merge even when only one season folder carries the year`() = runTest {
        val engine = MockEngine { request ->
            val q = request.url.parameters["q"].orEmpty()
            val body = when {
                q.contains("name = 'Kurumi'") -> """{"files":[{"id":"kurumi-root","name":"Kurumi","mimeType":"application/vnd.google-apps.folder"}]}"""
                q.startsWith("'kurumi-root' in parents") -> """{"files":[{"id":"sec-tv","name":"TV","mimeType":"application/vnd.google-apps.folder"}]}"""
                q.startsWith("'sec-tv' in parents") -> """{"files":[
                    {"id":"f1","name":"Ted (2024)","mimeType":"application/vnd.google-apps.folder"},
                    {"id":"f2","name":"Ted S02","mimeType":"application/vnd.google-apps.folder"}
                ]}"""
                q.startsWith("'f1' in parents") -> """{"files":[{"id":"e1","name":"Ted - S01E01 - Just Say Yes.mkv","mimeType":"video/x-matroska"}]}"""
                q.startsWith("'f2' in parents") -> """{"files":[{"id":"e2","name":"Ted.2x01.Talk.Dirty.To.Me.ENGLiSH.1080p.DLRip.AAC.x265-Pir8.mkv","mimeType":"video/x-matroska"}]}"""
                else -> """{"files":[]}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders)
        }
        val drive = DriveApi(
            HttpClient(engine),
            DriveCallExecutor(FakeTokenProvider(), RetryPolicy(jitterMs = 0), sleep = {}),
        )
        val repo = LibraryRepository(drive = drive, local = FakeLibraryLocalDataSource(), defaultRootFolderName = "Kurumi")

        repo.scanAll()

        val items = repo.observeLibrary().first()
        assertEquals(1, items.size)
        assertEquals(2, items.first().seasonCount)
        assertEquals(2024, items.first().item.year)
    }
}
