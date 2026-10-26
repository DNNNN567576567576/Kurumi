package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.repository.ScanState
import app.kurumi.core.settings.LibrarySettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val sections: List<LibrarySection> = emptyList(),
    val tmdbToken: String = "",
    val metadataLanguage: String = "en-US",
    val imageCacheLimitMb: Int = 250,
    val scanState: ScanState = ScanState.Idle,
)

class SettingsViewModel(
    private val repository: LibraryRepository,
    private val settings: LibrarySettings,
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = combine(
        repository.observeSections(),
        settings.tmdbToken,
        settings.metadataLanguage,
        settings.imageCacheLimitMb,
        repository.scanState,
    ) { sections, tmdbToken, lang, cacheMb, scanState ->
        SettingsUiState(
            sections = sections,
            tmdbToken = tmdbToken,
            metadataLanguage = lang,
            imageCacheLimitMb = cacheMb,
            scanState = scanState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            tmdbToken = settings.tmdbToken.value,
            metadataLanguage = settings.metadataLanguage.value,
            imageCacheLimitMb = settings.imageCacheLimitMb.value,
        ),
    )

    fun saveTmdbToken(token: String) {
        settings.setTmdbToken(token)
    }

    fun saveMetadataLanguage(language: String) {
        settings.setMetadataLanguage(language)
    }

    fun saveImageCacheLimitMb(limitMb: Int) {
        settings.setImageCacheLimitMb(limitMb)
    }

    fun scanAll() {
        viewModelScope.launch {
            repository.scanAll()
        }
    }

    fun syncIncremental() {
        viewModelScope.launch {
            repository.syncIncremental()
        }
    }

    fun scanSection(folderId: String) {
        viewModelScope.launch {
            repository.scanSection(folderId)
        }
    }

    fun removeSection(folderId: String) {
        viewModelScope.launch {
            repository.removeSection(folderId)
        }
    }

    fun retryUnmatchedMetadata() {
        viewModelScope.launch {
            repository.enrichUnmatched()
        }
    }
}
