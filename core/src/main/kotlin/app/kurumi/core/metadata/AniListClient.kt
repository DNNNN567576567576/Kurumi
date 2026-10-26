package app.kurumi.core.metadata

import app.kurumi.core.model.CastMember
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Free public AniList GraphQL v2 client (`https://graphql.anilist.co`).
 * Requires no API key and provides high-resolution posters, banners, synopses,
 * ratings, genres, and character/voice-actor cast for anime.
 */
class AniListClient(engineClient: HttpClient) {

    private val client = engineClient.config {
        expectSuccess = false
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true })
        }
    }

    suspend fun searchAnime(query: String, isSeries: Boolean): List<MetadataCandidate> {
        if (query.isBlank()) return emptyList()
        val resp = runCatching {
            client.post(ENDPOINT) {
                contentType(ContentType.Application.Json)
                setBody(GraphQlRequest(query = SEARCH_QUERY, variables = GraphQlVars(search = query)))
            }
        }.getOrNull() ?: return emptyList()

        if (!resp.status.isSuccess()) return emptyList()
        val data = runCatching { resp.body<AniListResponseDto>() }.getOrNull() ?: return emptyList()
        val mediaList = data.data?.Page?.media.orEmpty()

        return mediaList.map { media ->
            val english = media.title?.english?.takeIf { it.isNotBlank() }
            val romaji = media.title?.romaji?.takeIf { it.isNotBlank() }
            val native = media.title?.native?.takeIf { it.isNotBlank() }
            val primaryTitle = english ?: romaji ?: native ?: query
            val alternates = buildList {
                romaji?.let(::add)
                english?.let(::add)
                native?.let(::add)
                addAll(media.synonyms)
            }.distinct()

            val cast = media.characters?.edges.orEmpty().mapNotNull { edge ->
                val charName = edge.node?.name?.full ?: return@mapNotNull null
                val vaName = edge.voiceActors.firstOrNull()?.name?.full
                CastMember(
                    name = vaName ?: charName,
                    character = if (vaName != null) charName else edge.role,
                    photoUrl = edge.node.image?.large,
                )
            }

            val mediaIsSeries = media.format != "MOVIE"
            MetadataCandidate(
                provider = MetadataProvider.ANILIST,
                externalId = "anilist:${media.id}",
                anilistId = media.id,
                isSeries = isSeries || mediaIsSeries,
                title = primaryTitle,
                originalTitle = romaji ?: native,
                alternateTitles = alternates,
                year = media.startDate?.year,
                overview = media.description?.let(::stripHtml)?.takeIf { it.isNotBlank() },
                posterUrl = media.coverImage?.extraLarge ?: media.coverImage?.large,
                backdropUrl = media.bannerImage ?: media.coverImage?.extraLarge,
                rating = media.averageScore?.let { it / 10.0 },
                genres = media.genres,
                runtimeMinutes = media.duration,
                cast = cast,
            )
        }
    }

    companion object {
        const val ENDPOINT = "https://graphql.anilist.co"

        private val HTML_TAG_REGEX = Regex("<[^>]+>")

        internal fun stripHtml(raw: String): String =
            raw.replace("<br>", "\n")
                .replace("<br/>", "\n")
                .replace("<br />", "\n")
                .replace(HTML_TAG_REGEX, "")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&#039;", "'")
                .replace("&rsquo;", "'")
                .replace("&mdash;", "—")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()

        private const val SEARCH_QUERY = """
            query (${'$'}search: String) {
              Page(page: 1, perPage: 10) {
                media(search: ${'$'}search, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                  id
                  format
                  title { english romaji native }
                  synonyms
                  startDate { year }
                  description(asHtml: false)
                  averageScore
                  duration
                  genres
                  coverImage { extraLarge large }
                  bannerImage
                  characters(sort: [ROLE, RELEVANCE], perPage: 10) {
                    edges {
                      role
                      node { name { full } image { large } }
                      voiceActors(language: JAPANESE) { name { full } }
                    }
                  }
                }
              }
            }
        """
    }
}

@Serializable
internal data class GraphQlRequest(
    val query: String,
    val variables: GraphQlVars,
)

@Serializable
internal data class GraphQlVars(
    val search: String,
)

@Serializable
internal data class AniListResponseDto(
    val data: AniListDataDto? = null,
)

@Serializable
internal data class AniListDataDto(
    val Page: AniListPageDto? = null,
)

@Serializable
internal data class AniListPageDto(
    val media: List<AniListMediaDto> = emptyList(),
)

@Serializable
internal data class AniListMediaDto(
    val id: Int,
    val format: String? = null,
    val title: AniListTitleDto? = null,
    val synonyms: List<String> = emptyList(),
    val startDate: AniListDateDto? = null,
    val description: String? = null,
    val averageScore: Double? = null,
    val duration: Int? = null,
    val genres: List<String> = emptyList(),
    val coverImage: AniListCoverDto? = null,
    val bannerImage: String? = null,
    val characters: AniListCharactersDto? = null,
)

@Serializable
internal data class AniListTitleDto(
    val english: String? = null,
    val romaji: String? = null,
    val native: String? = null,
)

@Serializable
internal data class AniListDateDto(val year: Int? = null)

@Serializable
internal data class AniListCoverDto(
    val extraLarge: String? = null,
    val large: String? = null,
)

@Serializable
internal data class AniListCharactersDto(
    val edges: List<AniListCharEdgeDto> = emptyList(),
)

@Serializable
internal data class AniListCharEdgeDto(
    val role: String? = null,
    val node: AniListCharNodeDto? = null,
    val voiceActors: List<AniListVaDto> = emptyList(),
)

@Serializable
internal data class AniListCharNodeDto(
    val name: AniListNameDto? = null,
    val image: AniListImageDto? = null,
)

@Serializable
internal data class AniListVaDto(
    val name: AniListNameDto? = null,
)

@Serializable
internal data class AniListNameDto(val full: String? = null)

@Serializable
internal data class AniListImageDto(val large: String? = null)
