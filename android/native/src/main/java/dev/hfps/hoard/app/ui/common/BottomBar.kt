package dev.hfps.hoard.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** The shell's bottom bar: the navigation, or what the screen shows in its place ([ScreenBottomBar]). */
@Stable
class BottomBarSlot {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalBottomBar = staticCompositionLocalOf<BottomBarSlot?> { null }

/** While [visible], [content] takes the place of the navigation bar (ADR 0026 A: the actions of a selection). */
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
