package app.kurumi.core.metadata

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MetadataMatcherTest {

    private fun candidate(
        id: String,
        title: String,
        year: Int?,
        originalTitle: String? = null,
        alternates: List<String> = emptyList(),
    ) = MetadataCandidate(
        provider = MetadataProvider.TMDB,
        externalId = id,
        isSeries = false,
        title = title,
        originalTitle = originalTitle,
        alternateTitles = alternates,
        year = year,
    )

    @Test
    fun `picks exact year match over earlier first result with same title`() {
        val candidates = listOf(
            candidate("1", "Doctor Who", 1963),
            candidate("2", "Doctor Who", 2005),
        )
        val best = MetadataMatcher.pickBest("Doctor Who", 2005, candidates)
        assertNotNull(best)
        assertEquals("2", best.externalId)
    }

    @Test
    fun `matches anime by romaji alternate title when primary is English`() {
        val candidates = listOf(
            candidate(
                id = "anilist:154587",
                title = "Frieren: Beyond Journey's End",
                year = 2023,
                originalTitle = "Sousou no Frieren",
                alternates = listOf("Sousou no Frieren"),
            ),
            candidate(
                id = "anilist:999",
                title = "Some Other Fantasy",
                year = 2023,
            ),
        )
        val best = MetadataMatcher.pickBest("Sousou no Frieren", null, candidates)
        assertNotNull(best)
        assertEquals("anilist:154587", best.externalId)
    }

    @Test
    fun `ignores leading article differences and punctuation`() {
        val candidates = listOf(
            candidate("hangover-2", "The Hangover Part II", 2011),
            candidate("hangover-1", "The Hangover", 2009),
            candidate("hangover-3", "The Hangover Part III", 2013),
        )
        val best = MetadataMatcher.pickBest("Hangover Part II", 2011, candidates)
        assertNotNull(best)
        assertEquals("hangover-2", best.externalId)
    }

    @Test
    fun `rejects completely unrelated first search result`() {
        val candidates = listOf(
            candidate("wrong", "Quantum Cooking in Space", 2021),
        )
        val best = MetadataMatcher.pickBest("Inception", 2010, candidates)
        assertNull(best)
    }

    @Test
    fun `matches musical with subtitle prefix`() {
        val candidates = listOf(
            candidate("hadestown", "Hadestown", 2026),
        )
        val best = MetadataMatcher.pickBest("Hadestown The Musical", 2026, candidates)
        assertNotNull(best)
        assertEquals("hadestown", best.externalId)
    }
}
