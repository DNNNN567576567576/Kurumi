package app.kurumi.core.metadata

import kotlinx.serialization.Serializable

@Serializable
data class CatalogEnvelope(val meta: CatalogDetails)

@Serializable
data class CatalogDetails(
    val id: String,
    val name: String? = null,
    val description: String? = null,
    val poster: String? = null,
    val background: String? = null,
    val imdbRating: String? = null,
    val runtime: String? = null,
    val genres: List<String>? = null,
    val cast: List<String>? = null,
    val director: List<String>? = null,
    val videos: List<CatalogEpisode>? = null,
    val releaseInfo: String? = null,
)

@Serializable
data class CatalogEpisode(val season: Int? = null, val episode: Int? = null, val name: String? = null, val title: String? = null, val released: String? = null)
