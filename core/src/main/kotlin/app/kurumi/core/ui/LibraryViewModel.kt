package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.drive.DriveHttpException
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.model.ContinueWatchingEntry
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.repository.ScanState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibrarySortOption(val label: String) {
    TITLE("Title A–Z"),
    YEAR("Release Year"),
    ADDED("Date Added"),
    RATING("Rating"),
}

enum class WatchedFilter(val label: String) {
    ALL("All"),
    UNWATCHED("Unwatched"),
    WATCHED("Watched"),
}

data class HomeRow(
    val id: String,
    val title: String,
    val items: List<MediaItemWithSeasons>,
)

data class FixMatchUiState(
    val targetItem: MediaItem,
    val query: String,
    val loading: Boolean = false,
    val applying: Boolean = false,
    val results: List<MetadataCandidate> = emptyList(),
)

/** Why the library could not load: sign-in is needed, or something else went wrong. */
sealed interface LibraryError {
    data object AuthRequired : LibraryError
    data class Other(val message: String) : LibraryError
}

private fun Throwable.toLibraryError(): LibraryError = when {
    this is AuthRequiredException || (this is DriveHttpException && (code == 401 || code == 403)) -> LibraryError.AuthRequired
    else -> LibraryError.Other(DriveErrors.userMessage(this))
}

private data class LoadStatus(val done: Boolean = false, val error: LibraryError? = null)

data class LibraryUiState(
    val sections: List<LibrarySection> = emptyList(),
    /** Selected section filter (`null` = All sections). */
    val selectedSectionId: String? = null,
    val selectedTypeFilter: MediaType? = null,
    val searchQuery: String = "",
    val sortOption: LibrarySortOption = LibrarySortOption.TITLE,
    val watchedFilter: WatchedFilter = WatchedFilter.ALL,
    val selectedGenre: String? = null,
    val allItems: List<MediaItemWithSeasons> = emptyList(),
    val items: List<MediaItemWithSeasons> = emptyList(),
    val continueWatching: List<ContinueWatchingEntry> = emptyList(),
    val progressByFileId: Map<String, WatchProgress> = emptyMap(),
    val scanState: ScanState = ScanState.Idle,
    val initialLoadComplete: Boolean = false,
    val error: LibraryError? = null,
) {
    val movies: List<MediaItemWithSeasons>
        get() = items.filter { !it.item.isSeries }

    val series: List<MediaItemWithSeasons>
        get() = items.filter { it.item.isSeries }

    val availableGenres: List<String>
        get() = allItems
            .asSequence()
            .flatMap { it.item.genres.asSequence() }
            .distinct()
            .sorted()
            .toList()

    /** Featured hero item on the Home screen. */
    val heroItem: MediaItemWithSeasons?
        get() = allItems
            .sortedWith(
                compareByDescending<MediaItemWithSeasons> { it.item.backdropUrl != null }
                    .thenByDescending { it.item.posterUrl != null }
                    .thenByDescending { it.item.rating ?: 0.0 }
                    .thenByDescending { it.item.addedAt },
            )
            .firstOrNull()

    /** Up to 5 hero carousel items: [heroItem] first, then continue-watching, then recently added (backdrops only). */
    val featuredItems: List<MediaItemWithSeasons>
        get() {
            val hero = heroItem ?: return emptyList()
            val byId = allItems.associateBy { it.item.id }
            val others = continueWatching.mapNotNull { byId[it.item.id] } + allItems.sortedByDescending { it.item.addedAt }
            return (listOf(hero) + others.filter { it.item.backdropUrl != null }).distinctBy { it.item.id }.take(5)
        }

    /** Categorized rows for the Netflix-style Home screen. */
    val homeRows: List<HomeRow>
        get() {
            if (allItems.isEmpty()) return emptyList()
            val rows = mutableListOf<HomeRow>()

            val recentlyAdded = allItems.sortedByDescending { it.item.addedAt }.take(15)
            if (recentlyAdded.isNotEmpty()) {
                rows += HomeRow("recent", "Recently added", recentlyAdded)
            }

            val movieItems = allItems.filter { it.item.type == MediaType.MOVIE }
            if (movieItems.isNotEmpty()) {
                rows += HomeRow("movies", "Movies", movieItems)
            }

            val tvItems = allItems.filter { it.item.type == MediaType.TV_SHOW }
            if (tvItems.isNotEmpty()) {
                rows += HomeRow("tv", "TV shows", tvItems)
            }

            // Dynamic top genre rows
            val genreCounts = allItems
                .flatMap { entry -> entry.item.genres.map { genre -> genre to entry } }
                .groupBy({ it.first }, { it.second })
                .entries
                .filter { it.value.size >= 2 }
                .sortedByDescending { it.value.size }
                .take(4)

            for ((genre, genreEntries) in genreCounts) {
                rows += HomeRow("genre_$genre", genre, genreEntries.distinctBy { it.item.id })
            }

            return rows
        }

    fun isItemCompleted(entry: MediaItemWithSeasons): Boolean {
        return if (!entry.item.isSeries) {
            val fid = entry.item.driveFileId ?: return false
            progressByFileId[fid]?.completed == true
        } else {
            val eps = entry.seasons.flatMap { it.episodes }
            eps.isNotEmpty() && eps.all { progressByFileId[it.driveFileId]?.completed == true }
        }
    }
}

private data class FilterState(
    val selectedSectionId: String? = null,
    val selectedTypeFilter: MediaType? = null,
    val searchQuery: String = "",
    val sortOption: LibrarySortOption = LibrarySortOption.TITLE,
    val watchedFilter: WatchedFilter = WatchedFilter.ALL,
    val selectedGenre: String? = null,
)

/**
 * Shared ViewModel for Home rows, Library grid filtering/sorting, scanning, and manual "Fix Match" overrides.
 */
class LibraryViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val filters = MutableStateFlow(FilterState())
    private val status = MutableStateFlow(LoadStatus())

    private val _fixMatchState = MutableStateFlow<FixMatchUiState?>(null)
    val fixMatchState: StateFlow<FixMatchUiState?> = _fixMatchState.asStateFlow()
    private var fixSearchJob: Job? = null

    val state: StateFlow<LibraryUiState> = combine(
        combine(
            repository.observeSections(),
            repository.observeLibrary(null),
            repository.observeContinueWatching(),
        ) { sections, allItems, continueWatching -> Triple(sections, allItems, continueWatching) },
        combine(
            repository.observeWatchProgress(),
            repository.scanState,
            status,
        ) { progressMap, scanState, st -> Triple(progressMap, scanState, st) },
        filters,
    ) { (sections, allItems, continueWatching), (progressMap, scanState, st), f ->
        val validSelectedId = f.selectedSectionId?.takeIf { id -> sections.any { it.folderId == id } }

        val filtered = allItems
            .asSequence()
            .filter { entry ->
                validSelectedId == null || entry.item.sectionFolderId == validSelectedId
            }
            .filter { entry ->
                f.selectedTypeFilter == null || entry.item.type == f.selectedTypeFilter
            }
            .filter { entry ->
                val q = f.searchQuery.trim()
                if (q.isEmpty()) {
                    true
                } else {
                    entry.item.title.contains(q, ignoreCase = true) ||
                        entry.item.parsedTitle.contains(q, ignoreCase = true) ||
                        entry.item.genres.any { it.contains(q, ignoreCase = true) } ||
                        entry.item.cast.any { it.name.contains(q, ignoreCase = true) }
                }
            }
            .filter { entry ->
                f.selectedGenre == null || entry.item.genres.any { it.equals(f.selectedGenre, ignoreCase = true) }
            }
            .filter { entry ->
                when (f.watchedFilter) {
                    WatchedFilter.ALL -> true
                    WatchedFilter.WATCHED -> isEntryCompleted(entry, progressMap)
                    WatchedFilter.UNWATCHED -> !isEntryCompleted(entry, progressMap)
                }
            }
            .let { seq ->
                when (f.sortOption) {
                    LibrarySortOption.TITLE -> seq.sortedBy { it.item.title.lowercase() }
                    LibrarySortOption.YEAR -> seq.sortedWith(compareByDescending<MediaItemWithSeasons> { it.item.year ?: 0 }.thenBy { it.item.title.lowercase() })
                    LibrarySortOption.ADDED -> seq.sortedWith(compareByDescending<MediaItemWithSeasons> { it.item.addedAt }.thenBy { it.item.title.lowercase() })
                    LibrarySortOption.RATING -> seq.sortedWith(compareByDescending<MediaItemWithSeasons> { it.item.rating ?: 0.0 }.thenBy { it.item.title.lowercase() })
                }
            }
            .toList()

        LibraryUiState(
            sections = sections,
            selectedSectionId = validSelectedId,
            selectedTypeFilter = f.selectedTypeFilter,
            searchQuery = f.searchQuery,
            sortOption = f.sortOption,
            watchedFilter = f.watchedFilter,
            selectedGenre = f.selectedGenre,
            allItems = allItems,
            items = filtered,
            continueWatching = continueWatching,
            progressByFileId = progressMap,
            scanState = scanState,
            initialLoadComplete = st.done,
            error = st.error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    init {
        refresh()
    }

    /** Loads sections and syncs; failures land in [LibraryUiState.error] instead of escaping the coroutine. */
    fun refresh() {
        viewModelScope.launch {
            status.value = LoadStatus()
            try {
                val sections = repository.ensureDefaultSections()
                status.value = LoadStatus(done = true)
                if (sections.any { it.lastScannedAt == null }) {
                    repository.scanAll()
                } else {
                    repository.syncIncremental()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.value = LoadStatus(done = true, error = e.toLibraryError())
            }
        }
    }

    fun selectSection(folderId: String?) {
        filters.update { it.copy(selectedSectionId = folderId) }
    }

    fun selectTypeFilter(type: MediaType?) {
        filters.update { it.copy(selectedTypeFilter = type) }
    }

    fun updateSearchQuery(query: String) {
        filters.update { it.copy(searchQuery = query) }
    }

    fun selectSortOption(option: LibrarySortOption) {
        filters.update { it.copy(sortOption = option) }
    }

    fun selectWatchedFilter(filter: WatchedFilter) {
        filters.update { it.copy(watchedFilter = filter) }
    }

    fun selectGenre(genre: String?) {
        filters.update { it.copy(selectedGenre = genre) }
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

    fun assignFolderSection(folderId: String, name: String, type: MediaType) {
        viewModelScope.launch {
            repository.addOrUpdateSection(folderId, name, type)
            repository.scanSection(folderId)
        }
    }

    fun removeFromContinueWatching(entry: ContinueWatchingEntry) {
        viewModelScope.launch { repository.removeFromContinueWatching(entry) }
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

    private fun isEntryCompleted(entry: MediaItemWithSeasons, progressMap: Map<String, WatchProgress>): Boolean {
        return if (!entry.item.isSeries) {
            val fid = entry.item.driveFileId ?: return false
            progressMap[fid]?.completed == true
        } else {
            val eps = entry.seasons.flatMap { it.episodes }
            eps.isNotEmpty() && eps.all { progressMap[it.driveFileId]?.completed == true }
        }
    }
}
