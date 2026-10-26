package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.repository.ScanState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val sections: List<LibrarySection> = emptyList(),
    /** Selected section filter (`null` = All sections). */
    val selectedSectionId: String? = null,
    val items: List<MediaItemWithSeasons> = emptyList(),
    val scanState: ScanState = ScanState.Idle,
    val initialLoadComplete: Boolean = false,
) {
    val movies: List<MediaItemWithSeasons>
        get() = items.filter { !it.item.isSeries }

    val series: List<MediaItemWithSeasons>
        get() = items.filter { it.item.isSeries }
}

/**
 * Shared ViewModel for the Phase 2 library screen:
 * observes sections and grouped items (movies + shows/seasons/episodes) and triggers scans.
 */
class LibraryViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val selectedSectionId = MutableStateFlow<String?>(null)
    private val initialized = MutableStateFlow(false)

    val state: StateFlow<LibraryUiState> = combine(
        repository.observeSections(),
        selectedSectionId,
        repository.observeLibrary(null),
        repository.scanState,
        initialized,
    ) { sections, selectedId, allItems, scanState, initDone ->
        val validSelectedId = selectedId?.takeIf { id -> sections.any { it.folderId == id } }
        val filtered = if (validSelectedId == null) {
            allItems
        } else {
            allItems.filter { it.item.sectionFolderId == validSelectedId }
        }
        LibraryUiState(
            sections = sections,
            selectedSectionId = validSelectedId,
            items = filtered,
            scanState = scanState,
            initialLoadComplete = initDone,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    init {
        viewModelScope.launch {
            val existing = repository.observeSections()
            // Auto-bootstrap from My Drive/Kurumi and scan if the library hasn't been scanned yet
            val sections = repository.ensureDefaultSections()
            initialized.value = true
            if (sections.any { it.lastScannedAt == null }) {
                repository.scanAll()
            }
        }
    }

    fun selectSection(folderId: String?) {
        selectedSectionId.value = folderId
    }

    fun scanAll() {
        viewModelScope.launch {
            repository.scanAll()
        }
    }

    fun scanSection(folderId: String) {
        viewModelScope.launch {
            repository.scanSection(folderId)
        }
    }

    fun assignFolderSection(folderId: String, name: String, type: MediaType) {
        viewModelScope.launch {
            repository.addOrUpdateSection(folderId, name, type)
            repository.scanSection(folderId)
        }
    }

    fun removeSection(folderId: String) {
        viewModelScope.launch {
            repository.removeSection(folderId)
        }
    }
}
