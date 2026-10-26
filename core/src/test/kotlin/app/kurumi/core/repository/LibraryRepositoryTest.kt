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

private class FakeLibraryLocalDataSource : LibraryLocalDataSource {
    private val sectionsFlow = MutableStateFlow<List<LibrarySection>>(emptyList())
    private val itemsBySection = mutableMapOf<String, List<MediaItem>>()
    private val episodesBySection = mutableMapOf<String, List<EpisodeItem>>()
    private val itemsFlow = MutableStateFlow<List<MediaItemWithSeasons>>(emptyList())

    override fun observeSections(): Flow<List<LibrarySection>> = sectionsFlow

    override fun observeItemsWithSeasons(sectionFolderId: String?): Flow<List<MediaItemWithSeasons>> =
        itemsFlow.map { list ->
            if (sectionFolderId == null) list else list.filter { it.item.sectionFolderId == sectionFolderId }
        }

    override fun observeItemWithSeasons(itemId: String): Flow<MediaItemWithSeasons?> =
        itemsFlow.map { list -> list.find { it.item.id == itemId } }

    override suspend fun getSections(): List<LibrarySection> = sectionsFlow.value

    override suspend fun upsertSection(section: LibrarySection) {
        val current = sectionsFlow.value.toMutableList()
        val idx = current.indexOfFirst { it.folderId == section.folderId }
        if (idx >= 0) current[idx] = section else current += section
        sectionsFlow.value = current
    }

    override suspend fun removeSection(folderId: String) {
        sectionsFlow.value = sectionsFlow.value.filterNot { it.folderId == folderId }
        itemsBySection.remove(folderId)
        episodesBySection.remove(folderId)
        rebuild()
    }

    override suspend fun getItemWithSeasons(itemId: String): MediaItemWithSeasons? =
        itemsFlow.value.find { it.item.id == itemId }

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
    ) {
        itemsBySection[sectionFolderId] = items
        episodesBySection[sectionFolderId] = episodes
        sectionsFlow.value = sectionsFlow.value.map {
            if (it.folderId == sectionFolderId) it.copy(lastScannedAt = scannedAt) else it
        }
        rebuild()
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
        assertEquals(setOf(MediaType.MOVIE, MediaType.ANIME), sections.map { it.type }.toSet())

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
}
