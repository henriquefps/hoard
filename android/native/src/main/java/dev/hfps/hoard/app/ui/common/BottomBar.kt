package dev.hfps.hoard.app.ui.common

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * The shell's bottom bar: the floating navigation, which moves out of the way of the screen's list
 * ([HideNavigationWith]), or what the screen shows in its place ([ScreenBottomBar]).
 */
@Stable
class BottomBarSlot {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)

    /** The list of the screen on show; null: nothing scrolls. */
    internal var list by mutableStateOf<ScrollableState?>(null)
    private var hiding by mutableStateOf(NavigationHiding())

    private val canGoUp get() = list?.canScrollBackward == true
    private val canGoDown get() = list?.canScrollForward == true

    /** At the top or the bottom of the list, or nothing scrolls. */
    val atAnEnd: Boolean get() = !canGoUp || !canGoDown

    /** Whether the scrolling leaves the navigation on screen. */
    val navigationShown: Boolean get() = !hiding.hidden || atAnEnd

    fun scrolled(delta: Float, slop: Float) {
        hiding = hiding.scrolled(delta, canGoUp, canGoDown, slop)
    }

    fun showNavigation() {
        hiding = NavigationHiding()
    }
}

/**
 * When the floating navigation hides (ADR 0026 F): after [scrolled] adds up to `slop` px down the list, and it comes
 * back after as much up, so a trembling finger does nothing. [travel] is the way since the last turn. At an end of the
 * list it is on screen, and leaving that end starts from there.
 */
data class NavigationHiding(val hidden: Boolean = false, val travel: Float = 0f) {
    /** [delta] px of scroll, negative down the list, from where the list [canGoUp] and [canGoDown]. */
    fun scrolled(delta: Float, canGoUp: Boolean, canGoDown: Boolean, slop: Float): NavigationHiding {
        if (!canGoDown && delta < 0) return NavigationHiding()
        val from = if (canGoUp && canGoDown) this else NavigationHiding()
        val way = (if (from.travel * delta < 0) delta else from.travel + delta).coerceIn(-slop, slop)
        return NavigationHiding(hidden = if (way == -slop) true else if (way == slop) false else from.hidden, travel = way)
    }
}

val LocalBottomBar = staticCompositionLocalOf<BottomBarSlot?> { null }

/** While [visible], [content] takes the place of the navigation (ADR 0026 A: the actions of a selection). */
@Composable
fun ScreenBottomBar(visible: Boolean, content: @Composable () -> Unit) {
    val slot = LocalBottomBar.current ?: return
    val current by rememberUpdatedState(content)
    if (visible) {
        DisposableEffect(slot) {
            val mine: @Composable () -> Unit = { current() }
            slot.content = mine
            // The next screen may have put its own bar already.
            onDispose { if (slot.content === mine) slot.content = null }
        }
    }
}

/** On the main list ([state]) of a screen with the navigation, while it is on show: scrolling it hides the navigation. */
@Composable
fun HideNavigationWith(state: ScrollableState) {
    val slot = LocalBottomBar.current ?: return
    DisposableEffect(slot, state) {
        slot.list = state
        onDispose { if (slot.list === state) slot.list = null }
    }
}

/** Whether TalkBack (touch exploration) is on. */
@Composable
fun touchExploration(): State<Boolean> {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    return produceState(manager.isTouchExplorationEnabled, manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { value = it }
        manager.addTouchExplorationStateChangeListener(listener)
        value = manager.isTouchExplorationEnabled
        awaitDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
}
