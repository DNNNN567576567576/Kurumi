package app.kurumi.core.metadata

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Fuzzy title + year matcher so we never blindly pick the first API search result.
 *
 * Compares the query title against a candidate's primary title, original title,
 * and alternate titles (e.g. Romaji vs English for anime), then applies a year
 * bonus/penalty when both query and candidate have a release year.
 */
object MetadataMatcher {

    private val NON_ALNUM = Regex("[^a-z0-9\\s]+")
    private val WHITESPACE = Regex("\\s+")
    private val STOP_ARTICLES = setOf("the", "a", "an")

    /** Resolves a single exact catalog identity, leaving remakes and near matches for the picker. */
    fun exactImdbMatch(title: String, year: Int?, series: Boolean?, candidates: List<MetadataCandidate>): MetadataCandidate? {
        fun key(value: String) = value.lowercase().filter { it.isLetterOrDigit() }
        val wanted = key(title)
        if (wanted.isEmpty()) return null
        return candidates.distinctBy { it.externalId }.singleOrNull {
            it.provider == MetadataProvider.IMDB && key(it.title) == wanted &&
                (year == null || it.year == year) && (series == null || it.isSeries == series)
        }
    }

    /** Picks the highest-scoring candidate above [minScore], or `null` if none is close enough. */
    fun pickBest(
        queryTitle: String,
        queryYear: Int?,
        candidates: List<MetadataCandidate>,
        minScore: Double = 0.55,
    ): MetadataCandidate? {
        if (candidates.isEmpty() || queryTitle.isBlank()) return null
        return candidates
            .map { it to score(queryTitle, queryYear, it) }
            .filter { (_, s) -> s >= minScore }
            .maxByOrNull { (_, s) -> s }
            ?.first
    }

    /** Ranks candidates from best to worst for search UI or diagnostics. */
    fun rank(
        queryTitle: String,
        queryYear: Int?,
        candidates: List<MetadataCandidate>,
    ): List<MetadataCandidate> =
        candidates.sortedByDescending { score(queryTitle, queryYear, it) }

    fun score(
        queryTitle: String,
        queryYear: Int?,
        candidate: MetadataCandidate,
    ): Double {
        val allTitles = buildList {
            add(candidate.title)
            candidate.originalTitle?.takeIf { it.isNotBlank() }?.let(::add)
            addAll(candidate.alternateTitles.filter { it.isNotBlank() })
        }

        val bestTitleSim = allTitles.maxOfOrNull { titleSimilarity(queryTitle, it) } ?: 0.0
        val yearAdjustment = when {
            queryYear == null || candidate.year == null -> 0.0
            queryYear == candidate.year -> 0.22
            abs(queryYear - candidate.year) == 1 -> 0.10
            else -> -0.30
        }

        return (bestTitleSim + yearAdjustment).coerceIn(0.0, 1.25)
    }

    fun titleSimilarity(a: String, b: String): Double {
        val normA = normalize(a)
        val normB = normalize(b)
        if (normA.isEmpty() || normB.isEmpty()) return 0.0
        if (normA == normB) return 1.0

        val strippedA = stripLeadingArticle(normA)
        val strippedB = stripLeadingArticle(normB)
        if (strippedA.isNotEmpty() && strippedA == strippedB) return 0.98

        val editSim = levenshteinSimilarity(strippedA, strippedB)
        val tokenSim = tokenDiceSimilarity(strippedA, strippedB)

        // Musical / subtitle containment: e.g. "Hadestown The Musical" vs "Hadestown"
        val containmentBonus = if (
            strippedA.startsWith("$strippedB ") || strippedB.startsWith("$strippedA ")
        ) {
            0.12
        } else {
            0.0
        }

        return (max(editSim, tokenSim * 0.95) + containmentBonus).coerceAtMost(0.97)
    }

    internal fun normalize(raw: String): String =
        raw.lowercase()
            .replace("&", " and ")
            .replace(NON_ALNUM, " ")
            .replace(WHITESPACE, " ")
            .trim()

    private fun stripLeadingArticle(normalized: String): String {
        val parts = normalized.split(' ')
        return if (parts.size > 1 && parts.first() in STOP_ARTICLES) {
            parts.drop(1).joinToString(" ")
        } else {
            normalized
        }
    }

    private fun tokenDiceSimilarity(a: String, b: String): Double {
        val tokensA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val tokensB = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val intersection = tokensA.intersect(tokensB).size
        return (2.0 * intersection) / (tokensA.size + tokensB.size)
    }

    private fun levenshteinSimilarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
