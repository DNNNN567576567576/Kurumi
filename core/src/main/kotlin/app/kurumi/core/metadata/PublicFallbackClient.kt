package app.kurumi.core.metadata

import app.kurumi.core.model.CastMember
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Keyless public metadata fallbacks so Kurumi shows real posters, descriptions,
 * cast, and episode stills out of the box even before a TMDB token is added:
 *  - IMDb Suggestion API (`https://v3.sg.media-imdb.com`) + Wikipedia REST Summary for movies.
 *  - TVMaze (`https://api.tvmaze.com`) for TV shows, cartoons, and episode titles/stills.
 */
class PublicFallbackClient(engineClient: HttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = engineClient.config {
        expectSuccess = false
        install(ContentNegotiation) {
            json(this@PublicFallbackClient.json)
        }
    }

    suspend fun catalogDetails(type: String, id: String): CatalogDetails? {
        require(type == "series" || type == "movie")
        if (!id.matches(Regex("tt[0-9]+"))) return null
        return try {
            val response = client.get("https://v3-cinemeta.strem.io/meta/$type/$id.json")
            if (!response.status.isSuccess()) null else response.body<CatalogEnvelope>().meta.takeIf { it.id == id }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchMovies(query: String): List<MetadataCandidate> = searchImdb(query, includeSeries = false)

    suspend fun searchImdb(query: String, includeSeries: Boolean = true): List<MetadataCandidate> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val encoded = clean.encodeURLPathPart()
        val resp = runCatching {
            client.get("https://v3.sg.media-imdb.com/suggestion/x/$encoded.json") {
                header(HttpHeaders.UserAgent, "Kurumi/1.0")
            }
        }.getOrNull() ?: return emptyList()

        if (!resp.status.isSuccess()) return emptyList()
        val dto = runCatching { resp.body<ImdbSuggestResponseDto>() }.getOrNull() ?: return emptyList()

        return dto.items
            .filter { it.id?.matches(Regex("tt[0-9]+")) == true }
            .filter { it.qid == null || it.qid in MOVIE_QIDS || (includeSeries && it.qid in SERIES_QIDS) }
            .mapNotNull { item ->
                val id = item.id ?: return@mapNotNull null
                val title = item.title ?: return@mapNotNull null
                val rawPoster = item.image?.imageUrl
                val poster = rawPoster?.replace("._V1_.", "._V1_UX600_.")
                val backdrop = rawPoster?.replace("._V1_.", "._V1_UX1000_.")
                val cast = item.stars
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.map { CastMember(name = it) }
                    .orEmpty()

                MetadataCandidate(
                    provider = MetadataProvider.IMDB,
                    externalId = "imdb:$id",
                    isSeries = item.qid in SERIES_QIDS,
                    title = title,
                    year = item.year,
                    posterUrl = poster,
                    backdropUrl = backdrop,
                    cast = cast,
                )
            }
    }

    /** Fills missing cast photos (first 8 only) from the IMDb suggestion endpoint; failures leave photoUrl null. */
    suspend fun withCastPhotos(cast: List<CastMember>): List<CastMember> = coroutineScope {
        cast.mapIndexed { index, member ->
            async {
                if (index >= 8 || member.photoUrl != null) return@async member
                val photo = runCatching {
                    val resp = client.get("https://v3.sg.media-imdb.com/suggestion/x/${member.name.trim().encodeURLPathPart()}.json") {
                        header(HttpHeaders.UserAgent, "Kurumi/1.0")
                    }
                    if (resp.status.isSuccess()) personPhoto(member.name, resp.body<ImdbSuggestResponseDto>().items) else null
                }.getOrNull()
                if (photo == null) member else member.copy(photoUrl = photo)
            }
        }.awaitAll()
    }

    suspend fun enrichMovieFromWikipedia(candidate: MetadataCandidate): MetadataCandidate {
        if (!candidate.overview.isNullOrBlank()) return candidate
        val baseTitle = candidate.title.replace(' ', '_')
        val slugsToTry = buildList {
            if (candidate.year != null) add("${baseTitle}_(${candidate.year}_film)")
            add("${baseTitle}_(film)")
            add(baseTitle)
        }

        for (slug in slugsToTry) {
            val encoded = slug.encodeURLPathPart()
            val resp = runCatching {
                client.get("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded") {
                    header(HttpHeaders.UserAgent, "Kurumi/1.0")
                }
            }.getOrNull() ?: continue
            if (!resp.status.isSuccess()) continue
            val wiki = runCatching { resp.body<WikiSummaryDto>() }.getOrNull() ?: continue
            if (wiki.type == "disambiguation") continue
            val extract = wiki.extract?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val genres = extractGenresFromWikiDescription(wiki.description)
            return candidate.copy(
                overview = extract,
                genres = genres.ifEmpty { candidate.genres },
                posterUrl = candidate.posterUrl ?: wiki.originalImage?.source ?: wiki.thumbnail?.source,
                backdropUrl = candidate.backdropUrl ?: wiki.originalImage?.source ?: candidate.posterUrl,
            )
        }
        return candidate
    }

    private fun extractGenresFromWikiDescription(desc: String?): List<String> {
        if (desc.isNullOrBlank()) return emptyList()
        val lower = desc.lowercase()
        val matched = mutableListOf<String>()
        for ((keyword, label) in WIKI_GENRE_KEYWORDS) {
            if (lower.contains(keyword)) matched += label
        }
        return matched.distinct().take(3)
    }

    suspend fun searchTvShows(query: String): List<MetadataCandidate> {
        if (query.isBlank()) return emptyList()
        val resp = runCatching {
            client.get("https://api.tvmaze.com/search/shows") {
                parameter("q", query)
            }
        }.getOrNull() ?: return emptyList()

        if (!resp.status.isSuccess()) return emptyList()
        val results = runCatching { resp.body<List<TvMazeSearchHitDto>>() }.getOrNull() ?: return emptyList()

        return results.map { hit ->
            val show = hit.show
            val poster = show.image?.original ?: show.image?.medium
            MetadataCandidate(
                provider = MetadataProvider.TVMAZE,
                externalId = "tvmaze:${show.id}",
                tvmazeId = show.id,
                isSeries = true,
                title = show.name,
                year = show.premiered?.take(4)?.toIntOrNull(),
                overview = show.summary?.let(AniListClient::stripHtml)?.takeIf { it.isNotBlank() },
                posterUrl = poster?.replace("http://", "https://"),
                backdropUrl = poster?.replace("http://", "https://"),
                rating = show.rating?.average,
                genres = show.genres,
                runtimeMinutes = show.averageRuntime ?: show.runtime,
            )
        }
    }

    suspend fun fetchTvMazeCast(tvmazeId: Int): List<CastMember> {
        val resp = runCatching {
            client.get("https://api.tvmaze.com/shows/$tvmazeId/cast")
        }.getOrNull() ?: return emptyList()
        if (!resp.status.isSuccess()) return emptyList()
        val list = runCatching { resp.body<List<TvMazeCastEntryDto>>() }.getOrNull() ?: return emptyList()
        return list.take(12).mapNotNull { entry ->
            val person = entry.person ?: return@mapNotNull null
            CastMember(
                name = person.name,
                character = entry.character?.name,
                photoUrl = (person.image?.medium ?: person.image?.original)?.replace("http://", "https://"),
            )
        }
    }

    suspend fun fetchTvMazeEpisodes(tvmazeId: Int): List<EpisodeMetadata> {
        val resp = runCatching {
            client.get("https://api.tvmaze.com/shows/$tvmazeId/episodes")
        }.getOrNull() ?: return emptyList()
        if (!resp.status.isSuccess()) return emptyList()
        val list = runCatching { resp.body<List<TvMazeEpisodeDto>>() }.getOrNull() ?: return emptyList()
        return list.mapNotNull { ep ->
            val s = ep.season ?: return@mapNotNull null
            val e = ep.number ?: return@mapNotNull null
            EpisodeMetadata(
                seasonNumber = s,
                episodeNumber = e,
                title = ep.name?.takeIf { it.isNotBlank() },
                overview = ep.summary?.let(AniListClient::stripHtml)?.takeIf { it.isNotBlank() },
                stillUrl = (ep.image?.original ?: ep.image?.medium)?.replace("http://", "https://"),
                runtimeMinutes = ep.runtime,
            )
        }
    }

    companion object {
        /** First person ("nm") result whose label equals [name] (case-insensitive) -> small photo URL, else null. */
        internal fun personPhoto(name: String, items: List<ImdbSuggestItemDto>): String? =
            items.firstOrNull { it.id?.startsWith("nm") == true && it.title.equals(name.trim(), ignoreCase = true) }
                ?.image?.imageUrl?.replace("._V1_.", "._V1_UX300_.")

        private val SERIES_QIDS = setOf("tvSeries", "tvMiniSeries")
        private val MOVIE_QIDS = setOf("movie", "tvMovie", "short", "video", "tvSpecial")
        private val WIKI_GENRE_KEYWORDS = listOf(
            "action" to "Action",
            "adventure" to "Adventure",
            "animation" to "Animation",
            "animated" to "Animation",
            "biographical" to "Biography",
            "comedy" to "Comedy",
            "tragicomedy" to "Comedy",
            "crime" to "Crime",
            "documentary" to "Documentary",
            "drama" to "Drama",
            "fantasy" to "Fantasy",
            "horror" to "Horror",
            "musical" to "Musical",
            "mystery" to "Mystery",
            "romance" to "Romance",
            "romantic" to "Romance",
            "science fiction" to "Sci-Fi",
            "sci-fi" to "Sci-Fi",
            "thriller" to "Thriller",
            "war" to "War",
            "western" to "Western",
        )
    }
}

@Serializable
internal data class ImdbSuggestResponseDto(
    @SerialName("d") val items: List<ImdbSuggestItemDto> = emptyList(),
)

@Serializable
internal data class ImdbSuggestItemDto(
    val id: String? = null,
    @SerialName("l") val title: String? = null,
    @SerialName("y") val year: Int? = null,
    @SerialName("s") val stars: String? = null,
    val qid: String? = null,
    @SerialName("i") val image: ImdbImageDto? = null,
)

@Serializable
internal data class ImdbImageDto(
    val imageUrl: String? = null,
)

@Serializable
internal data class WikiSummaryDto(
    val type: String? = null,
    val title: String? = null,
    val description: String? = null,
    val extract: String? = null,
    val thumbnail: WikiImageDto? = null,
    @SerialName("originalimage") val originalImage: WikiImageDto? = null,
)

@Serializable
internal data class WikiImageDto(
    val source: String? = null,
)

@Serializable
internal data class TvMazeSearchHitDto(
    val score: Double = 0.0,
    val show: TvMazeShowDto,
)

@Serializable
internal data class TvMazeShowDto(
    val id: Int,
    val name: String,
    val premiered: String? = null,
    val runtime: Int? = null,
    val averageRuntime: Int? = null,
    val genres: List<String> = emptyList(),
    val summary: String? = null,
    val rating: TvMazeRatingDto? = null,
    val image: TvMazeImageDto? = null,
)

@Serializable
internal data class TvMazeRatingDto(val average: Double? = null)

@Serializable
internal data class TvMazeImageDto(
    val medium: String? = null,
    val original: String? = null,
)

@Serializable
internal data class TvMazeCastEntryDto(
    val person: TvMazePersonDto? = null,
    val character: TvMazeCharacterDto? = null,
)

@Serializable
internal data class TvMazePersonDto(
    val name: String,
    val image: TvMazeImageDto? = null,
)

@Serializable
internal data class TvMazeCharacterDto(val name: String? = null)

@Serializable
internal data class TvMazeEpisodeDto(
    val season: Int? = null,
    val number: Int? = null,
    val name: String? = null,
    val runtime: Int? = null,
    val summary: String? = null,
    val image: TvMazeImageDto? = null,
)
