package app.kurumi.core.repository

import app.kurumi.core.drive.DriveChangesBatch
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaType
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.metadata.MetadataMatcher
import app.kurumi.core.metadata.MetadataProvider
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ScanHintsTest {
    @Test fun movesRefreshBothSectionsAndSkipUnrelatedSections() = runTest {
        val hints = ScanHints()
        val movie = LibrarySection("movies", "Movies", MediaType.MOVIE, 12)
        val shows = movie.copy(folderId = "shows")
        val other = movie.copy(folderId = "other")
        hints.record("movies", 12, setOf("movies", "clip"))
        hints.record("shows", 12, setOf("shows", "season"))
        hints.record("other", 12, setOf("other"))
        val change = DriveChangesBatch("token", setOf("clip"), emptySet(), mapOf("clip" to setOf("season")))
        assertTrue(hints.affected(movie, change))
        assertTrue(hints.affected(shows, change))
        assertFalse(hints.affected(other, change))
        assertTrue(hints.affected(other.copy(lastScannedAt = 13), change))
        assertTrue(hints.affected(other, change.copy(parentsByFile = emptyMap())))
        assertTrue(hints.affected(movie, change.copy(changedFileIds = emptySet(), removedFileIds = setOf("clip"))))
    }

    @Test fun missedMatchesExpire() = runTest {
        val hints = ScanHints()
        hints.saveMisses(mapOf("title" to 100L))
        assertEquals(setOf("title"), hints.recentMisses(101).keys)
        assertTrue(hints.recentMisses(100 + 6 * 60 * 60 * 1000L).isEmpty())
    }

    @Test fun automaticMatchesRequireOneCompatibleIdentity() {
        val film = MetadataCandidate(MetadataProvider.IMDB, "imdb:tt1", isSeries = false, title = "Monster", year = 2023)
        val show = film.copy(externalId = "imdb:tt2", isSeries = true, year = 2004)
        val choices = listOf(film, show)
        assertNull(MetadataMatcher.exactImdbMatch("Monster", null, null, choices))
        assertEquals(show, MetadataMatcher.exactImdbMatch("Monster", null, true, choices))
        assertEquals(film, MetadataMatcher.exactImdbMatch("Monster", 2023, null, choices))
        assertNull(MetadataMatcher.exactImdbMatch("Monsters", null, null, choices))
        val georgian = film.copy(title = "ფესვები")
        assertEquals(georgian, MetadataMatcher.exactImdbMatch("ფესვები", null, null, listOf(georgian)))
    }
}
