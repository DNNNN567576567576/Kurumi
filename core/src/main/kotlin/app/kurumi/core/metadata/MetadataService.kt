package app.kurumi.core.metadata

import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaType

/**
 * Orchestrates metadata lookup and enrichment across TMDB, AniList GraphQL,
 * and keyless public fallbacks (TVMaze + iTunes).
 */
class MetadataService(
    private val tmdb: TmdbClient,
    private val anilist: AniListClient,
    private val fallback: PublicFallbackClient,
) {

    /**
     * Searches across appropriate providers for manual "Fix Match" or automatic matching,
     * ranked by [MetadataMatcher] fuzzy title + year similarity.
     */
    suspend fun searchCandidates(
        query: String,
        year: Int? = null,
        type: MediaType = MediaType.MOVIE,
        isSeries: Boolean = type.defaultEpisodic,
    ): List<MetadataCandidate> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()

        val rawCandidates = mutableListOf<MetadataCandidate>()

        if (isSeries) {
            if (tmdb.isConfigured) {
                rawCandidates += tmdb.searchTv(cleanQuery, year)
                if (rawCandidates.isEmpty() && year != null) {
                    rawCandidates += tmdb.searchTv(cleanQuery, null)
                }
            }
            if (!tmdb.isConfigured || rawCandidates.isEmpty()) {
                rawCandidates += anilist.searchAnime(cleanQuery, isSeries = true)
            }
            if (!tmdb.isConfigured || rawCandidates.isEmpty()) {
                rawCandidates += fallback.searchTvShows(cleanQuery)
            }
        } else {
            if (tmdb.isConfigured) {
                rawCandidates += tmdb.searchMovies(cleanQuery, year)
                if (rawCandidates.isEmpty() && year != null) {
                    rawCandidates += tmdb.searchMovies(cleanQuery, null)
                }
            }
            if (!tmdb.isConfigured || rawCandidates.isEmpty()) {
                rawCandidates += fallback.searchMovies(cleanQuery)
            }
        }

        return MetadataMatcher.rank(cleanQuery, year, rawCandidates.distinctBy { it.externalId })
    }

    suspend fun withCastPhotos(cast: List<app.kurumi.core.model.CastMember>) = fallback.withCastPhotos(cast)

    suspend fun findExactImdb(item: MediaItem): MetadataCandidate? {
        val match = MetadataMatcher.exactImdbMatch(item.parsedTitle, item.year, item.isSeries,
            fallback.searchImdb(item.parsedTitle)) ?: return null
        val details = fallback.catalogDetails(if (item.isSeries) "series" else "movie", match.externalId.removePrefix("imdb:"))
            ?: return null
        return match.copy(
            posterUrl = details.poster ?: match.posterUrl,
            backdropUrl = details.background ?: match.backdropUrl,
            rating = details.imdbRating?.toDoubleOrNull(),
            overview = details.description,
            genres = details.genres.orEmpty(),
            cast = details.cast?.map { app.kurumi.core.model.CastMember(it) }.orEmpty().ifEmpty { match.cast },
            runtimeMinutes = details.runtime?.substringBefore(" ")?.toIntOrNull(),
        )
    }

    /**
     * Finds and enriches the best metadata candidate for [item] using fuzzy title + year logic.
     * Returns `null` if no candidate passes the confidence threshold.
     */
    suspend fun findBestMatch(item: MediaItem): MetadataCandidate? {
        findExactImdb(item)?.let { return enrichFullDetails(it) }
        val candidates = searchCandidates(
            query = item.parsedTitle,
            year = item.year,
            type = item.type,
            isSeries = item.isSeries,
        )
        val best = MetadataMatcher.pickBest(item.parsedTitle, item.year, candidates) ?: return null
        return enrichFullDetails(best)
    }

    /** Enriches a chosen candidate (e.g. from Fix Match) with cast, runtime, and genres. */
    suspend fun enrichFullDetails(candidate: MetadataCandidate): MetadataCandidate {
        var enriched = when {
            candidate.tmdbId != null && tmdb.isConfigured -> tmdb.enrichCandidate(candidate)
            candidate.provider == MetadataProvider.IMDB -> fallback.enrichMovieFromWikipedia(candidate)
                .let { it.copy(cast = fallback.withCastPhotos(it.cast)) }
            candidate.tvmazeId != null && candidate.cast.isEmpty() -> {
                val cast = fallback.fetchTvMazeCast(candidate.tvmazeId)
                candidate.copy(cast = cast)
            }
            else -> candidate
        }

        // If an AniList series doesn't have a tvmazeId yet and TMDB isn't configured,
        // attach a matching TVMaze ID so we can still populate episode titles and stills.
        if (enriched.isSeries && enriched.tmdbId == null && enriched.tvmazeId == null) {
            val tvMazeHit = MetadataMatcher.pickBest(
                enriched.title,
                enriched.year,
                fallback.searchTvShows(enriched.title),
            )
            if (tvMazeHit?.tvmazeId != null) {
                enriched = enriched.copy(tvmazeId = tvMazeHit.tvmazeId)
            }
        }
        return enriched
    }

    /**
     * Enriches [episodes] with episode titles, overviews, runtimes, and episode still images.
     * Supports both standard `(season, episode)` numbering and absolute anime numbering
     * (e.g. `Naruto S06E135` where 135 is the 135th episode overall).
     */
    suspend fun enrichEpisodes(
        candidate: MetadataCandidate,
        episodes: List<EpisodeItem>,
    ): List<EpisodeItem> {
        if (episodes.isEmpty() || !candidate.isSeries) return episodes

        val seasonNumbers = episodes.map { it.seasonNumber }.toSet()
        val fetchedMeta: List<EpisodeMetadata> = when {
            candidate.tmdbId != null && tmdb.isConfigured -> {
                seasonNumbers.flatMap { s -> tmdb.fetchSeasonEpisodes(candidate.tmdbId, s) }
            }
            candidate.tvmazeId != null -> {
                fallback.fetchTvMazeEpisodes(candidate.tvmazeId)
            }
            else -> emptyList()
        }

        if (fetchedMeta.isEmpty()) return episodes

        val bySeasonEp = fetchedMeta.associateBy { it.seasonNumber to it.episodeNumber }
        val flatOrdered = fetchedMeta.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

        return episodes.map { ep ->
            val match = bySeasonEp[ep.seasonNumber to ep.episodeNumber]
                ?: ep.absoluteEpisodeNumber?.let { abs -> flatOrdered.getOrNull(abs - 1) }
                ?: flatOrdered.getOrNull(ep.episodeNumber - 1)

            if (match == null) {
                ep
            } else {
                val hasGenericTitle = ep.title.startsWith("Episode ", ignoreCase = true) ||
                    ep.title.startsWith("Episodes ", ignoreCase = true)
                ep.copy(
                    title = if (hasGenericTitle && !match.title.isNullOrBlank()) match.title else ep.title,
                    overview = match.overview ?: ep.overview,
                    stillUrl = match.stillUrl ?: ep.stillUrl,
                    runtimeMinutes = match.runtimeMinutes ?: ep.runtimeMinutes,
                )
            }
        }
    }

    fun applyCandidateToItem(
        item: MediaItem,
        candidate: MetadataCandidate,
        lockMatch: Boolean,
    ): MediaItem = item.copy(
        title = candidate.title,
        year = candidate.year ?: item.year,
        tmdbId = candidate.tmdbId,
        anilistId = candidate.anilistId,
        posterUrl = candidate.posterUrl,
        backdropUrl = candidate.backdropUrl ?: candidate.posterUrl,
        overview = candidate.overview,
        rating = candidate.rating,
        genres = candidate.genres,
        runtimeMinutes = candidate.runtimeMinutes,
        cast = candidate.cast,
        matchLocked = lockMatch,
    )
}
