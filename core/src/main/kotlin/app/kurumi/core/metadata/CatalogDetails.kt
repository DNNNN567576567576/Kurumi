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
    val releaseInfo: String? = null,
)
