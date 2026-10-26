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

    fun setPickedFolder(folder: FolderRef?)
}
