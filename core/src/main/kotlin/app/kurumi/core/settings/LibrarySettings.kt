package app.kurumi.core.settings

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

@Serializable
data class FolderRef(val id: String, val name: String)

/** Small persisted settings. Android implements it with SharedPreferences. */
interface LibrarySettings {
    /** Name of the root folder in My Drive (default "Kurumi" -> G:\My Drive\Kurumi). */
    val rootFolderName: String

    /** The folder the user picked in the browser (Phase 1); later replaced by library sections. */
    val pickedFolder: StateFlow<FolderRef?>

    /** TMDB v4 Bearer token or v3 API key (defaults to local.properties / BuildConfig). */
    val tmdbToken: StateFlow<String>

    /** TMDB metadata language tag (e.g. "en-US", "ja-JP", "ka-GE"). */
    val metadataLanguage: StateFlow<String>

    /** Maximum disk cache size in MB for posters, backdrops, and episode stills. */
    val imageCacheLimitMb: StateFlow<Int>

    fun setPickedFolder(folder: FolderRef?)
    fun setTmdbToken(token: String)
    fun setMetadataLanguage(language: String)
    fun setImageCacheLimitMb(limitMb: Int)
}
