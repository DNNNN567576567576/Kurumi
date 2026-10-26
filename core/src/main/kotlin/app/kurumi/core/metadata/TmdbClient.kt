package app.kurumi.core.metadata

import app.kurumi.core.model.CastMember
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * TMDB v3 REST client. Accepts either a v4 Read Access Token (JWT Bearer token)
 * or a v3 32-character API key.
 */
class TmdbClient(
    engineClient: HttpClient,
    private val tokenProvider: () -> String,
    private val languageProvider: () -> String = { "en-US" },
) {
    private val client = engineClient.config {
        expectSuccess = false
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true })
        }
    }

    val isConfigured: Boolean
        get() = tokenProvider().isNotBlank()

    suspend fun searchMovies(query: String, year: Int? = null): List<MetadataCandidate> {
        val token = tokenProvider().trim()
        if (token.isEmpty() || query.isBlank()) return emptyList()
        val resp = client.get("$BASE/search/movie") {
            applyAuth(token)
            parameter("query", query)
            parameter("language", languageProvider())
            if (year != null) parameter("year", year)
        }
        if (!resp.status.isSuccess()) return emptyList()
        val page = resp.body<TmdbSearchListDto>()
        return page.results.map { it.toCandidate(isSeries = false) }
    }

    suspend fun searchTv(query: String, year: Int? = null): List<MetadataCandidate> {
        val token = tokenProvider().trim()
        if (token.isEmpty() || query.isBlank()) return emptyList()
        val resp = client.get("$BASE/search/tv") {
            applyAuth(token)
            parameter("query", query)
            parameter("language", languageProvider())
            if (year != null) parameter("first_air_date_year", year)
        }
        if (!resp.status.isSuccess()) return emptyList()
        val page = resp.body<TmdbSearchListDto>()
        return page.results.map { it.toCandidate(isSeries = true) }
    }

    suspend fun enrichCandidate(candidate: MetadataCandidate): MetadataCandidate {
        val tmdbId = candidate.tmdbId ?: return candidate
        val token = tokenProvider().trim()
        if (token.isEmpty()) return candidate
        val endpoint = if (candidate.isSeries) "$BASE/tv/$tmdbId" else "$BASE/movie/$tmdbId"
        val resp = client.get(endpoint) {
            applyAuth(token)
            parameter("language", languageProvider())
            parameter("append_to_response", "credits")
        }
        if (!resp.status.isSuccess()) return candidate
        val details = resp.body<TmdbDetailsDto>()
        val genres = details.genres.map { it.name }
        val runtime = details.runtime ?: details.episodeRunTime.firstOrNull()
        val cast = details.credits?.cast.orEmpty().take(12).map {
            CastMember(
                name = it.name,
                character = it.character,
                photoUrl = it.profilePath?.let { p -> "$IMAGE_BASE/w300$p" },
            )
        }
        return candidate.copy(
            overview = details.overview?.takeIf { it.isNotBlank() } ?: candidate.overview,
            posterUrl = details.posterPath?.let { "$IMAGE_BASE/w500$it" } ?: candidate.posterUrl,
            backdropUrl = details.backdropPath?.let { "$IMAGE_BASE/w1280$it" } ?: candidate.backdropUrl,
            rating = details.voteAverage?.takeIf { it > 0.0 } ?: candidate.rating,
            genres = genres.ifEmpty { candidate.genres },
            runtimeMinutes = runtime ?: candidate.runtimeMinutes,
            cast = cast.ifEmpty { candidate.cast },
        )
    }

    suspend fun fetchSeasonEpisodes(tmdbId: Int, seasonNumber: Int): List<EpisodeMetadata> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return emptyList()
        val resp = client.get("$BASE/tv/$tmdbId/season/$seasonNumber") {
            applyAuth(token)
            parameter("language", languageProvider())
        }
        if (!resp.status.isSuccess()) return emptyList()
        val dto = resp.body<TmdbSeasonDto>()
        return dto.episodes.map { ep ->
            EpisodeMetadata(
                seasonNumber = seasonNumber,
                episodeNumber = ep.episodeNumber,
                title = ep.name?.takeIf { it.isNotBlank() },
                overview = ep.overview?.takeIf { it.isNotBlank() },
                stillUrl = ep.stillPath?.let { "$IMAGE_BASE/w500$it" },
                runtimeMinutes = ep.runtime,
            )
        }
    }

    private fun HttpRequestBuilder.applyAuth(token: String) {
        if (token.startsWith("eyJ") || token.length > 40) {
            header(HttpHeaders.Authorization, "Bearer $token")
        } else {
            parameter("api_key", token)
        }
    }

    private fun TmdbSearchItemDto.toCandidate(isSeries: Boolean): MetadataCandidate {
        val displayTitle = (if (isSeries) name else title) ?: originalName ?: originalTitle ?: "Untitled"
        val origTitle = if (isSeries) originalName else originalTitle
        val dateStr = if (isSeries) firstAirDate else releaseDate
        val year = dateStr?.take(4)?.toIntOrNull()
        return MetadataCandidate(
            provider = MetadataProvider.TMDB,
            externalId = "tmdb:${if (isSeries) "tv" else "movie"}:$id",
            tmdbId = id,
            isSeries = isSeries,
            title = displayTitle,
            originalTitle = origTitle,
            year = year,
            overview = overview?.takeIf { it.isNotBlank() },
            posterUrl = posterPath?.let { "$IMAGE_BASE/w500$it" },
            backdropUrl = backdropPath?.let { "$IMAGE_BASE/w1280$it" },
            rating = voteAverage?.takeIf { it > 0.0 },
        )
    }

    companion object {
        const val BASE = "https://api.themoviedb.org/3"
        const val IMAGE_BASE = "https://image.tmdb.org/t/p"
    }
}

@Serializable
internal data class TmdbSearchListDto(
    val results: List<TmdbSearchItemDto> = emptyList(),
)

@Serializable
internal data class TmdbSearchItemDto(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
)

@Serializable
internal data class TmdbDetailsDto(
    val id: Int,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    val genres: List<TmdbGenreDto> = emptyList(),
    val credits: TmdbCreditsDto? = null,
)

@Serializable
internal data class TmdbGenreDto(val id: Int, val name: String)

@Serializable
internal data class TmdbCreditsDto(val cast: List<TmdbCastDto> = emptyList())

@Serializable
internal data class TmdbCastDto(
    val name: String,
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
internal data class TmdbSeasonDto(
    val episodes: List<TmdbEpisodeDto> = emptyList(),
)

@Serializable
internal data class TmdbEpisodeDto(
    @SerialName("episode_number") val episodeNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    val runtime: Int? = null,
)
