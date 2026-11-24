package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.metadata.MetadataCandidate
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.SeasonGroup
import app.kurumi.core.model.WatchProgress
import app.kurumi.core.repository.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class PlayTarget(
    val driveFileId: String,
    val displayTitle: String,
    val buttonLabel: String,
    val progressFraction: Float,
)

data class DetailsUiState(
    val entry: MediaItemWithSeasons? = null,
    val selectedSeasonNumber: Int? = null,
    val progressByFileId: Map<String, WatchProgress> = emptyMap(),
) {
    val selectedSeason: SeasonGroup?
        get() {
            val seasons = entry?.seasons.orEmpty()
            return seasons.find { it.seasonNumber == selectedSeasonNumber } ?: seasons.firstOrNull()
        }

    val isAllWatched: Boolean
        get() {
            val e = entry ?: return false
            return if (!e.item.isSeries) {
                val fid = e.item.driveFileId ?: return false
                progressByFileId[fid]?.completed == true
            } else {
                val eps = e.seasons.flatMap { it.episodes }
                eps.isNotEmpty() && eps.all { progressByFileId[it.driveFileId]?.completed == true }
            }
        }

    val primaryPlayTarget: PlayTarget?
        get() {
            val e = entry ?: return null
            if (!e.item.isSeries) {
                val fid = e.item.driveFileId ?: return null
                val prog = progressByFileId[fid]
                val title = buildString {
                    append(e.item.title)
                    e.item.year?.let { append(" ($it)") }
                }
                val isResumable = prog != null && !prog.completed && prog.positionMs > 10_000L
                val label = when {
                    isResumable -> "Resume"
                    prog?.completed == true -> "Play Again"
                    else -> "Play"
                }
                return PlayTarget(
                    driveFileId = fid,
                    displayTitle = title,
                    buttonLabel = label,
                    progressFraction = if (isResumable) prog?.fraction ?: 0f else 0f,
                )
            }

            val allEpisodes = e.seasons.flatMap { it.episodes }
            if (allEpisodes.isEmpty()) return null

            // 1. Most recently updated in-progress episode
            val inProgressEp = allEpisodes
                .mapNotNull { ep -> progressByFileId[ep.driveFileId]?.let { ep to it } }
                .filter { (_, p) -> !p.completed && p.positionMs > 10_000L }
                .maxByOrNull { (_, p) -> p.updatedAt }

            if (inProgressEp != null) {
                val (ep, prog) = inProgressEp
                return PlayTarget(
                    driveFileId = ep.driveFileId,
                    displayTitle = formatEpisodeDisplayTitle(e.item.title, ep),
                    buttonLabel = "Resume S%02dE%02d".format(Locale.US, ep.seasonNumber, ep.episodeNumber),
                    progressFraction = prog.fraction,
                )
            }

            // 2. Next unwatched episode after last completed
            val lastCompletedIdx = allEpisodes.indexOfLast { ep -> progressByFileId[ep.driveFileId]?.completed == true }
            val targetEp = if (lastCompletedIdx >= 0 && lastCompletedIdx + 1 < allEpisodes.size) {
                allEpisodes[lastCompletedIdx + 1]
            } else {
                allEpisodes.firstOrNull { progressByFileId[it.driveFileId]?.completed != true } ?: allEpisodes.first()
            }

            return PlayTarget(
                driveFileId = targetEp.driveFileId,
                displayTitle = formatEpisodeDisplayTitle(e.item.title, targetEp),
                buttonLabel = "Play S%02dE%02d".format(Locale.US, targetEp.seasonNumber, targetEp.episodeNumber),
                progressFraction = 0f,
            )
        }

    companion object {
        fun formatEpisodeDisplayTitle(showTitle: String, ep: EpisodeItem): String =
            "%s · S%02dE%02d · %s".format(Locale.US, showTitle, ep.seasonNumber, ep.episodeNumber, ep.title)
    }
}

class DetailsViewModel(
    private val itemId: String,
    private val repository: LibraryRepository,
) : ViewModel() {

    private val selectedSeasonNumber = MutableStateFlow<Int?>(null)

    private val _fixMatchState = MutableStateFlow<FixMatchUiState?>(null)
    val fixMatchState: StateFlow<FixMatchUiState?> = _fixMatchState.asStateFlow()
    private var fixSearchJob: Job? = null

    val state: StateFlow<DetailsUiState> = combine(
        repository.observeItem(itemId),
        selectedSeasonNumber,
        repository.observeWatchProgress(),
    ) { entry, seasonNum, progressMap ->
        DetailsUiState(
            entry = entry,
            selectedSeasonNumber = seasonNum ?: entry?.seasons?.firstOrNull()?.seasonNumber,
            progressByFileId = progressMap,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailsUiState(),
    )

    init {
        viewModelScope.launch { repository.backfillCastPhotos(itemId) }
    }

    fun selectSeason(seasonNumber: Int) {
        selectedSeasonNumber.value = seasonNumber
    }

    fun toggleItemWatched() {
        val current = state.value
        val targetWatched = !current.isAllWatched
        viewModelScope.launch {
            repository.setItemWatched(itemId, targetWatched)
        }
    }

    fun toggleEpisodeWatched(ep: EpisodeItem) {
        val currentlyWatched = state.value.progressByFileId[ep.driveFileId]?.completed == true
        viewModelScope.launch {
            repository.setEpisodeWatched(ep, !currentlyWatched)
        }
    }

    fun openFixMatch() {
        val item = state.value.entry?.item ?: return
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
