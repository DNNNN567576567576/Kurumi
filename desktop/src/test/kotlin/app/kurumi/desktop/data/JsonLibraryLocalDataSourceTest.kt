package app.kurumi.desktop.data

import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.WatchProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class JsonLibraryLocalDataSourceTest {

    @Test
    fun `persists sections, items, episodes, and watch progress across restarts`() = runTest {
        val tempFile = Files.createTempFile("kurumi-desktop-test", ".json").toFile()
        tempFile.deleteOnExit()

        val ds1 = JsonLibraryLocalDataSource(storageFile = tempFile)
        ds1.upsertSection(LibrarySection("sec-1", "Movies", MediaType.MOVIE, lastScannedAt = 100L))
        ds1.replaceSectionContent(
            sectionFolderId = "sec-1",
            items = listOf(
                MediaItem(
                    id = "movie:f1",
                    sectionFolderId = "sec-1",
                    type = MediaType.MOVIE,
                    isSeries = false,
                    title = "Fight Club",
                    parsedTitle = "Fight Club",
                    year = 1999,
                    driveFileId = "f1",
                ),
            ),
            episodes = emptyList<EpisodeItem>(),
            scannedAt = 200L,
            changesStartPageToken = "tok-99",
        )
        ds1.upsertWatchProgress(
            WatchProgress(
                driveFileId = "f1",
                mediaItemId = "movie:f1",
                positionMs = 30_000L,
                durationMs = 120_000L,
                completed = false,
                updatedAt = 300L,
            ),
        )

        // Reload from disk in a fresh instance
        val ds2 = JsonLibraryLocalDataSource(storageFile = tempFile)
        val sections = ds2.observeSections().first()
        assertEquals(1, sections.size)
        assertEquals("tok-99", sections.first().changesStartPageToken)

        val found = ds2.findItemByDriveFileId("f1")
        assertNotNull(found)
        assertEquals("Fight Club", found.item.title)

        val prog = ds2.getWatchProgress("f1")
        assertNotNull(prog)
        assertEquals(30_000L, prog.positionMs)
    }
}
