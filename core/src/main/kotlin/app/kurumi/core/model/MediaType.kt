package app.kurumi.core.model

/**
 * Kind of content a library section holds. New kinds (MANGA, BOOK) can be added
 * later; [isVideo] lets the UI pick the right viewer without touching existing code.
 */
enum class MediaType(val displayName: String, val isVideo: Boolean) {
    MOVIE("Movies", true),
    TV_SHOW("TV Shows", true),
    ANIME("Anime", true),
    CARTOON("Cartoons", true),
    // Future: MANGA("Manga", false), BOOK("Books", false)
}

/** A user-chosen Drive folder that is treated as one library section. */
data class LibrarySection(
    val folderId: String,
    val name: String,
    val type: MediaType,
)
