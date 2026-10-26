package app.kurumi.data

import android.content.Context
import app.kurumi.core.settings.FolderRef
import app.kurumi.core.settings.LibrarySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

class PrefsLibrarySettings(
    context: Context,
    override val rootFolderName: String,
) : LibrarySettings {
    private val prefs = context.getSharedPreferences("kurumi_settings", Context.MODE_PRIVATE)

    private val _picked = MutableStateFlow(
        prefs.getString(KEY_PICKED, null)?.let { runCatching { Json.decodeFromString<FolderRef>(it) }.getOrNull() },
    )
    override val pickedFolder: StateFlow<FolderRef?> = _picked.asStateFlow()

    override fun setPickedFolder(folder: FolderRef?) {
        prefs.edit().apply {
            if (folder == null) remove(KEY_PICKED) else putString(KEY_PICKED, Json.encodeToString(FolderRef.serializer(), folder))
        }.apply()
        _picked.value = folder
    }

    private companion object {
        const val KEY_PICKED = "picked_folder"
    }
}
