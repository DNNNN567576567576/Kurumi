package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.repository.ScanState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FixMatchUiState(
    val targetItem: MediaItem,
    val query: String,
    val loading: Boolean = false,
    val applying: Boolean = false,
    val results: List<MetadataCandidate> = emptyList(),
)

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
 * Shared ViewModel for library browsing, scanning, and manual "Fix Match" overrides.
 */
class LibraryViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val selectedSectionId = MutableStateFlow<String?>(null)
    private val initialized = MutableStateFlow(false)

    private val _fixMatchState = MutableStateFlow<FixMatchUiState?>(null)
    val fixMatchState: StateFlow<FixMatchUiState?> = _fixMatchState.asStateFlow()
    private var fixSearchJob: Job? = null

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
            val sections = repository.ensureDefaultSections()
            initialized.value = true
            if (sections.any { it.lastScannedAt == null }) {
                repository.scanAll()
            } else {
                repository.enrichUnmatched()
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

    fun openFixMatch(item: MediaItem) {
        val initialQuery = item.title.ifBlank { item.parsedTitle }
        _fixMatchState.value = FixMatchUiState(
            targetItem = item,
            query = initialQuery,
            loading = true,
        )
        searchFixMatch(initialQuery)
    }

    fun updateFixMatchQuery(query: String) {
        _fixMatchState.update { it?.copy(query = query) }
    }

    fun searchFixMatch(query: String = _fixMatchState.value?.query.orEmpty()) {
        val current = _fixMatchState.value ?: return
        fixSearchJob?.cancel()
        fixSearchJob = viewModelScope.launch {
            _fixMatchState.update { it?.copy(query = query, loading = true) }
            val results = repository.searchMetadataForItem(current.targetItem.id, query)
            _fixMatchState.update { it?.copy(loading = false, results = results) }
        }
    }

    fun applyFixMatch(candidate: MetadataCandidate) {
        val current = _fixMatchState.value ?: return
        viewModelScope.launch {
            _fixMatchState.update { it?.copy(applying = true) }
            repository.applyManualMatch(current.targetItem.id, candidate)
            _fixMatchState.value = null
        }
    }

    fun clearFixMatchToFilename() {
        val current = _fixMatchState.value ?: return
        viewModelScope.launch {
            _fixMatchState.update { it?.copy(applying = true) }
            repository.clearMatchToFilename(current.targetItem.id)
            _fixMatchState.value = null
        }
    }

    fun closeFixMatch() {
        fixSearchJob?.cancel()
        _fixMatchState.value = null
    }
}
