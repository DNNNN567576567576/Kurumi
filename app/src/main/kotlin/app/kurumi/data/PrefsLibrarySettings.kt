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
    defaultTmdbToken: String = "",
) : LibrarySettings {
    private val prefs = context.getSharedPreferences("kurumi_settings", Context.MODE_PRIVATE)

    private val _picked = MutableStateFlow(
        prefs.getString(KEY_PICKED, null)?.let { runCatching { Json.decodeFromString<FolderRef>(it) }.getOrNull() },
    )
    override val pickedFolder: StateFlow<FolderRef?> = _picked.asStateFlow()

    private val _tmdbToken = MutableStateFlow(
        prefs.getString(KEY_TMDB_TOKEN, null)?.takeIf { it.isNotBlank() } ?: defaultTmdbToken,
    )
    override val tmdbToken: StateFlow<String> = _tmdbToken.asStateFlow()

    private val _metadataLanguage = MutableStateFlow(
        prefs.getString(KEY_METADATA_LANG, null) ?: "en-US",
    )
    override val metadataLanguage: StateFlow<String> = _metadataLanguage.asStateFlow()

    private val _imageCacheLimitMb = MutableStateFlow(
        prefs.getInt(KEY_IMAGE_CACHE_MB, 250).coerceIn(50, 2000),
    )
    override val imageCacheLimitMb: StateFlow<Int> = _imageCacheLimitMb.asStateFlow()

    override fun setPickedFolder(folder: FolderRef?) {
        prefs.edit().apply {
            if (folder == null) remove(KEY_PICKED) else putString(KEY_PICKED, Json.encodeToString(FolderRef.serializer(), folder))
        }.apply()
        _picked.value = folder
    }

    override fun setTmdbToken(token: String) {
        val trimmed = token.trim()
        prefs.edit().putString(KEY_TMDB_TOKEN, trimmed).apply()
        _tmdbToken.value = trimmed
    }

    override fun setMetadataLanguage(language: String) {
        val trimmed = language.trim().ifEmpty { "en-US" }
        prefs.edit().putString(KEY_METADATA_LANG, trimmed).apply()
        _metadataLanguage.value = trimmed
    }

    override fun setImageCacheLimitMb(limitMb: Int) {
        val clamped = limitMb.coerceIn(50, 2000)
        prefs.edit().putInt(KEY_IMAGE_CACHE_MB, clamped).apply()
        _imageCacheLimitMb.value = clamped
    }

    private companion object {
        const val KEY_PICKED = "picked_folder"
        const val KEY_TMDB_TOKEN = "tmdb_token"
        const val KEY_METADATA_LANG = "metadata_lang"
        const val KEY_IMAGE_CACHE_MB = "image_cache_mb"
    }
}
