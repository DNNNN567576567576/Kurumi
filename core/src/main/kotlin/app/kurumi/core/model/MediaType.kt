package app.kurumi.core.model

import kotlinx.serialization.Serializable

/**
 * Kind of content a library section holds. New kinds (MANGA, BOOK) can be added
 * later; [isVideo] lets the UI pick the right viewer without touching existing code.
 */
@Serializable
enum class MediaType(val displayName: String, val isVideo: Boolean, val defaultEpisodic: Boolean) {
    MOVIE("Movies", isVideo = true, defaultEpisodic = false),
    TV_SHOW("TV Shows", isVideo = true, defaultEpisodic = true),
    ANIME("Anime", isVideo = true, defaultEpisodic = true),
    CARTOON("Cartoons", isVideo = true, defaultEpisodic = true),
    // Future: MANGA("Manga", isVideo = false, defaultEpisodic = true), BOOK("Books", isVideo = false, defaultEpisodic = false)
}

/** A user-chosen Drive folder that is treated as one library section. */
@Serializable
data class LibrarySection(
    val folderId: String,
    val name: String,
    val type: MediaType,
    val lastScannedAt: Long? = null,
    val changesStartPageToken: String? = null,
)
