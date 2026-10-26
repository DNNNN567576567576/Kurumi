package app.kurumi.core.metadata

import app.kurumi.core.model.CastMember
import kotlinx.serialization.Serializable

@Serializable
enum class MetadataProvider {
    TMDB,
    ANILIST,
    TVMAZE,
    IMDB,
}

@Serializable
data class MetadataCandidate(
    val provider: MetadataProvider,
    val externalId: String,
    val tmdbId: Int? = null,
    val anilistId: Int? = null,
    val tvmazeId: Int? = null,
    val isSeries: Boolean,
    val title: String,
    val originalTitle: String? = null,
    val alternateTitles: List<String> = emptyList(),
    val year: Int? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    val cast: List<CastMember> = emptyList(),
)

@Serializable
data class EpisodeMetadata(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
    val runtimeMinutes: Int? = null,
)
