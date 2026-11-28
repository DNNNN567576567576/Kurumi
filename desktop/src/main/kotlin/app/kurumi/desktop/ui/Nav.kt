package app.kurumi.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kurumi.core.lists.SavedTitle
import app.kurumi.core.lists.Shelf
import app.kurumi.desktop.player.PlayRequest

sealed interface Screen {
    data object Home : Screen
    data class Details(val itemId: String) : Screen
    data object Settings : Screen
    data object Folders : Screen
    data class Imdb(val entry: SavedTitle? = null, val shelf: Shelf = Shelf.WANT, val rematch: Boolean = false) : Screen
    data class Collections(val shelf: Shelf) : Screen
    data class Player(val request: PlayRequest) : Screen
}

/** Minimal back stack; [pushing] tells the transition which way to slide. */
class Navigator {
    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Home))
        private set
    var pushing = true
        private set
    /** Bumped by Ctrl+F; Home focuses its search field when it changes. */
    var searchSignal by mutableIntStateOf(0)

    /** A screen can claim Back first (e.g. Folders walking up a level); return true when handled. */
    var backHook: (() -> Boolean)? = null

    val top: Screen get() = stack.last()

    fun back() { if (backHook?.invoke() != true) pop() }

    fun push(s: Screen) { pushing = true; stack = stack + s }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        pushing = false
        stack = stack.dropLast(1)
        return true
    }

    /** Library tabs: null = On Drive (Home), otherwise the shelf; swaps in place so Back doesn't walk through tabs. */
    fun selectShelf(shelf: Shelf?) {
        val onShelf = top is Screen.Collections
        when {
            shelf == null && onShelf -> pop()
            shelf == null -> Unit
            onShelf -> { pushing = true; stack = stack.dropLast(1) + Screen.Collections(shelf) }
            else -> push(Screen.Collections(shelf))
        }
    }

    fun resetToHome() { pushing = false; stack = listOf(Screen.Home) }
}
