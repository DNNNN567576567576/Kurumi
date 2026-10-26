package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.model.DriveItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.settings.FolderRef
import app.kurumi.core.settings.LibrarySettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowserState(
    /** Breadcrumb from the starting folder down to the current one. */
    val path: List<FolderRef> = emptyList(),
    val items: List<DriveItem> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val authRequired: Boolean = false,
    val pickedFolderId: String? = null,
    /** Map of folderId -> LibrarySection for badges & section assignment. */
    val sectionsByFolderId: Map<String, LibrarySection> = emptyMap(),
) {
    val current: FolderRef? get() = path.lastOrNull()
    val canGoUp: Boolean get() = path.size > 1
    val currentSection: LibrarySection? get() = current?.id?.let { sectionsByFolderId[it] }
}

/**
 * Drive folder browser: starts in `My Drive/<rootFolderName>` (e.g. `My Drive/Kurumi`)
 * and lets the user browse folders, play any video directly, or assign any folder as a
 * typed [LibrarySection] (`Movies`, `TV Shows`, `Anime`, `Cartoons`).
 */
class BrowserViewModel(
    private val drive: DriveApi,
    private val settings: LibrarySettings,
    private val repository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(BrowserState(pickedFolderId = settings.pickedFolder.value?.id))
    val state: StateFlow<BrowserState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeSections().collect { list ->
                _state.update { it.copy(sectionsByFolderId = list.associateBy { s -> s.folderId }) }
            }
        }
        start()
    }

    /** (Re)initialises the starting folder. Call again after signing in. */
    fun start() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, authRequired = false) }
            try {
                val startPath = resolveStartPath()
                _state.update { it.copy(path = startPath) }
                loadCurrent()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    private suspend fun resolveStartPath(): List<FolderRef> {
        val myDrive = FolderRef("root", "My Drive")
        val root = drive.findFolder(settings.rootFolderName, "root")
            ?: return settings.pickedFolder.value?.let { listOf(myDrive, it) } ?: listOf(myDrive)
        return listOf(myDrive, FolderRef(root.id, root.name))
    }

    fun open(item: DriveItem) {
        if (!item.isFolder) return
        _state.update { it.copy(path = it.path + FolderRef(item.id, item.name)) }
        reload()
    }

    fun goUp(): Boolean {
        val s = _state.value
        if (!s.canGoUp) return false
        _state.update { it.copy(path = it.path.dropLast(1)) }
        reload()
        return true
    }

    fun goTo(index: Int) {
        val s = _state.value
        if (index !in s.path.indices || index == s.path.lastIndex) return
        _state.update { it.copy(path = it.path.take(index + 1)) }
        reload()
    }

    fun setCurrentFolderSection(type: MediaType) {
        val current = _state.value.current ?: return
        if (current.id == "root") return
        settings.setPickedFolder(current)
        _state.update { it.copy(pickedFolderId = current.id) }
        viewModelScope.launch {
            repository.addOrUpdateSection(current.id, current.name, type)
            repository.scanSection(current.id)
        }
    }

    fun removeCurrentFolderSection() {
        val current = _state.value.current ?: return
        viewModelScope.launch {
            repository.removeSection(current.id)
        }
    }

    fun reload() {
        if (_state.value.path.isEmpty()) {
            start(); return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                loadCurrent()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    private suspend fun loadCurrent() {
        val folder = _state.value.current ?: return
        _state.update { it.copy(loading = true, error = null, authRequired = false) }
        val items = drive.listChildren(folder.id)
            .filter { it.isFolder || it.isVideo }
        _state.update { it.copy(items = items, loading = false) }
    }

    private fun fail(e: Throwable) {
        _state.update {
            it.copy(
                loading = false,
                authRequired = e is AuthRequiredException,
                error = if (e is AuthRequiredException) null else DriveErrors.userMessage(e),
            )
        }
    }
}
