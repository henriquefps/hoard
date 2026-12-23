package dev.hfps.hoard.app.ui.common

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Drag to select (ADR 0026 A), one gesture for every grid and list: a pure model ([DragSelection], [cellAt],
 * [edgeSpeed]; DragSelectTest) and the modifier over it ([dragToSelect]).
 */

/** An item on screen: its [index] in the lazy layout (display order) and its bounds in the layout (px). */
data class DragCell(val index: Int, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    operator fun contains(p: Offset): Boolean = p.x >= left && p.x < right && p.y >= top && p.y < bottom
}

/**
 * One drag: the range between the item it started on ([anchor]) and the one under the finger, selected on top of what
 * was selected [before] it, or cleared from it (not [select]). Going back shrinks the range, and what the drag no
 * longer covers is again as it was before. [keyAt] gives an index's key, null for what cannot be selected (a header).
 */
class DragSelection(private val before: Set<String>, val anchor: Int, private val select: Boolean, private val keyAt: (Int) -> String?) {
    var at: Int = anchor
        private set

    val selection: Set<String>
        get() {
            val range = (minOf(anchor, at)..maxOf(anchor, at)).mapNotNull(keyAt)
            return if (select) before + range else before - range.toSet()
        }

    /** Moves the end of the range to [index]; how many items entered it (0 when it shrank or did not move). */
    fun moveTo(index: Int): Int {
        val old = minOf(anchor, at)..maxOf(anchor, at)
        at = index
        return (minOf(anchor, at)..maxOf(anchor, at)).count { it !in old && keyAt(it) != null }
    }
}

/**
 * The item a finger at [p] reaches in a drag from [anchor], in reading order: over a header, a gap or the empty end of
 * a line it is the last item before the finger when it is past the anchor, the first one after it otherwise.
 */
fun cellAt(cells: List<DragCell>, p: Offset, anchor: Int): Int? {
    val before = cells.filter { it.bottom <= p.y || (it.top <= p.y && it.left <= p.x) }.maxOfOrNull { it.index }
    if (before != null && before >= anchor) return before
    val after = cells.filter { it.top > p.y || (it.bottom > p.y && it.right > p.x) }.minOfOrNull { it.index }
    return after?.coerceAtMost(anchor) ?: before
}

/** How fast the list scrolls with the finger at [y]: 0 away from the edges, up to ±[max] at the edge and beyond. */
fun edgeSpeed(y: Float, height: Float, zone: Float, max: Float): Float = when {
    y < zone -> -max * ((zone - y) / zone).coerceAtMost(1f)
    y > height - zone -> max * ((y - (height - zone)) / zone).coerceAtMost(1f)
    else -> 0f
}

/** The selectable items on screen; [isItem] by index leaves out headers and footers. */
fun LazyGridState.dragCells(isItem: (Int) -> Boolean): List<DragCell> = layoutInfo.run {
    visibleItemsInfo.filter { isItem(it.index) }.map {
        val top = (it.offset.y - viewportStartOffset).toFloat()
        DragCell(it.index, it.offset.x.toFloat(), top, (it.offset.x + it.size.width).toFloat(), top + it.size.height)
    }
}

fun LazyListState.dragCells(isItem: (Int) -> Boolean): List<DragCell> = layoutInfo.run {
    visibleItemsInfo.filter { isItem(it.index) }.map {
        val top = (it.offset - viewportStartOffset).toFloat()
        DragCell(it.index, 0f, top, viewportSize.width.toFloat(), top + it.size)
    }
}

private val EDGE_ZONE = 72.dp
private val MAX_SPEED = 1400.dp // per second

/**
 * Drag to select on the box of a lazy grid or list ([state]):
 * - a long press selects the item and, without lifting, dragging extends the range to the finger;
 * - while something is selected, a drag that starts sideways selects too, or clears when it starts on a selected item;
 * - near the top and bottom edges the list scrolls by itself and the range keeps growing.
 *
 * [keys] is the key by layout index, null for what cannot be selected, and is never changed in place: a drag keeps the
 * order it started with, so what a sync brings in meanwhile is in no range.
 *
 * It watches the gesture before the items and the list (Initial pass) and takes it over only once it is a selection:
 * taps, vertical drags and a second finger (pinch) before that go on as usual. An outer modifier that consumes the
 * touch first (the fast scroller) keeps it. The items give accessibility its long click themselves.
 */
@Composable
fun Modifier.dragToSelect(
    state: ScrollableState,
    cells: () -> List<DragCell>,
    keys: List<String?>,
    selected: Set<String>,
    onSelected: (Set<String>) -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentCells by rememberUpdatedState(cells)
    val currentKeys by rememberUpdatedState(keys)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelected by rememberUpdatedState(onSelected)
    return pointerInput(state) {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // Taken by the fast scroller, or a touch that only stops a fling.
                if (down.isConsumed || state.isScrollInProgress) return@awaitEachGesture
                val start = currentCells().firstOrNull { down.position in it }?.index ?: return@awaitEachGesture
                // The list may change under the finger (a sync): the drag keeps the order it started with.
                val order = currentKeys
                val startKey = order.getOrNull(start) ?: return@awaitEachGesture
                val before = currentSelected
                val select = when (awaitStart(down.id, down.position, sideways = before.isNotEmpty())) {
                    Start.None -> return@awaitEachGesture
                    Start.LongPress -> true
                    Start.Sideways -> startKey !in before
                }
                val drag = DragSelection(before, start, select, order::getOrNull)
                var finger = down.position
                var moved = false
                fun follow() {
                    // The cells are the list's as it is now: from there to the drag's order by key.
                    val now = currentKeys
                    val anchor = now.find(startKey, start)
                    if (anchor < 0) return
                    val cell = cellAt(currentCells(), finger, anchor) ?: return
                    val index = order.find(now.getOrNull(cell) ?: return, cell)
                    if (index < 0 || index == drag.at) return
                    if (drag.moveTo(index) > 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnSelected(drag.selection)
                }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnSelected(drag.selection)
                fun speed() = edgeSpeed(finger.y, size.height.toFloat(), EDGE_ZONE.toPx(), MAX_SPEED.toPx())
                var scroll: Job? = null
                fun scrollAtEdge() {
                    if (speed() == 0f || scroll?.isActive == true) return
                    scroll = launch {
                        var last = withFrameNanos { it }
                        do {
                            val now = withFrameNanos { it }
                            val scrolled = state.dispatchRawDelta(speed() * (now - last) / 1_000_000_000f)
                            follow()
                            last = now
                            // Away from the edge, or at the end of the list: the next move starts it again.
                        } while (scrolled != 0f)
                    }
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        finger = change.position
                        if (!moved && (finger - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        // A long press near an edge scrolls only once the finger moves.
                        if (moved) {
                            follow()
                            scrollAtEdge()
                        }
                    }
                } finally {
                    scroll?.cancel()
                }
            }
        }
    }
}

/** Where [key] is, searched only when it has left [hint]: no search per finger move while the list stays as it was. */
private fun List<String?>.find(key: String, hint: Int): Int = if (getOrNull(hint) == key) hint else indexOf(key)

private enum class Start { None, LongPress, Sideways }

/** Waits, consuming nothing, until the touch is a selection or something else (a tap, a scroll, a pinch). */
private suspend fun AwaitPointerEventScope.awaitStart(id: PointerId, from: Offset, sideways: Boolean): Start =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == id }
            if (change == null || !change.pressed || event.changes.count { it.pressed } > 1) return@withTimeoutOrNull Start.None
            val moved = change.position - from
            if (moved.getDistance() > viewConfiguration.touchSlop) {
                if (!sideways || abs(moved.x) <= abs(moved.y)) return@withTimeoutOrNull Start.None
                change.consume()
                return@withTimeoutOrNull Start.Sideways
            }
        }
        @Suppress("UNREACHABLE_CODE") Start.None
    } ?: Start.LongPress
