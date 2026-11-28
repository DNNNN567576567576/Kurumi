package app.kurumi.core.data

import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryDedupeTest {
    private fun movie(id: String, section: String, addedAt: Long = 1, poster: String? = null) = MediaItem(
        id = id, sectionFolderId = section, type = MediaType.MOVIE, isSeries = false,
        title = id, parsedTitle = id, addedAt = addedAt, posterUrl = poster,
    )

    private fun ep(file: String, item: String) = EpisodeItem(
        driveFileId = file, mediaItemId = item, sectionFolderId = "s", seasonNumber = 1,
        episodeNumber = 1, title = "e", fileName = "f",
    )

    @Test
    fun `same movie in two sections collapses, matched row wins`() {
        val out = LibraryDedupe.items(listOf(movie("movie:a", "parent", addedAt = 9), movie("movie:a", "child", addedAt = 1, poster = "p")))
        assertEquals(1, out.size)
        assertEquals("child", out.single().sectionFolderId)
    }

    @Test
    fun `repair drops duplicate episodes, orphans and empty series`() {
        val series = movie("series:x", "s").copy(isSeries = true)
        val empty = movie("series:y", "s").copy(isSeries = true)
        val (items, eps) = LibraryDedupe.repair(
            listOf(series, series, empty, movie("movie:a", "s")),
            listOf(ep("f1", "series:x"), ep("f1", "series:x"), ep("f2", "gone")),
        )
        assertEquals(setOf("series:x", "movie:a"), items.map { it.id }.toSet())
        assertEquals(listOf("f1"), eps.map { it.driveFileId })
    }
}
