package app.kurumi.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveErrors
import app.kurumi.core.model.DriveItem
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
) {
    val current: FolderRef? get() = path.lastOrNull()
    val canGoUp: Boolean get() = path.size > 1
}

/**
 * Phase 1 folder browser: starts in the picked folder, or "My Drive/<rootFolderName>",
 * or My Drive itself, and lets the user navigate and pick a folder.
 */
class BrowserViewModel(
    private val drive: DriveApi,
    private val settings: LibrarySettings,
) : ViewModel() {

    private val _state = MutableStateFlow(BrowserState(pickedFolderId = settings.pickedFolder.value?.id))
    val state: StateFlow<BrowserState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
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
        settings.pickedFolder.value?.let { return listOf(myDrive, it) }
        val root = drive.findFolder(settings.rootFolderName, "root")
            ?: return listOf(myDrive)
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

    fun pickCurrentFolder() {
        val current = _state.value.current ?: return
        val picked = current.takeIf { it.id != "root" }
        settings.setPickedFolder(picked)
        _state.update { it.copy(pickedFolderId = picked?.id) }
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
