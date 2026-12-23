package dev.hfps.hoard.app

import android.os.Looper
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.gallery.FakeThumbs
import dev.hfps.hoard.app.gallery.GallerySamples
import dev.hfps.hoard.app.gallery.GallerySelection
import dev.hfps.hoard.app.gallery.GridRow
import dev.hfps.hoard.app.gallery.layout
import dev.hfps.hoard.app.ui.gallery.GalleryContent
import dev.hfps.hoard.app.ui.gallery.GalleryUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Drag to select over the real Gallery grid (ADR 0026 A): the touches and what they must leave alone. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-port-xhdpi")
class DragToSelectTest {
    @get:Rule val compose = createComposeRule()

    private val grid = LazyGridState()
    private var ui by mutableStateOf(GalleryUi(layout(GallerySamples.big(600), byMonth = false)))
    private var columns by mutableIntStateOf(4)
    private var selection by mutableStateOf(GallerySelection())
    private var opened: String? = null

    private fun start() {
        compose.setContent {
            FixedNowTheme(darkTheme = false) {
                GalleryContent(ui.copy(columns = columns), FakeThumbs, grid = grid, onColumns = { columns = it }, onOpen = { opened = it }, selection = selection, onSelection = { selection = it })
            }
        }
        settle()
    }

    private fun settle() {
        repeat(5) { shadowOf(Looper.getMainLooper()).idle() }
        compose.waitForIdle()
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("gallery-grid").performTouchInput(block)
        settle()
    }

    /** The middle of the [n]th photo on screen. */
    private fun at(n: Int): Offset = grid.layoutInfo.visibleItemsInfo.filter { ui.layout!!.rows[it.index] is GridRow.Cell }[n].let {
        Offset(it.offset.x + it.size.width / 2f, it.offset.y + it.size.height / 2f)
    }

    private fun keys(range: IntRange) = ui.layout!!.entries.subList(range.first, range.last + 1).map { it.key }

    private fun TouchInjectionScope.longPress(p: Offset) {
        down(p)
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        move()
    }

    @Test fun aLongPressSelectsAndTheDragExtendsAndShrinks() {
        start()
        // Days of six in four columns: photos 0-3 and 4-5, a header, 6-9…
        val (from, far, back) = Triple(at(1), at(8), at(4))
        touch { longPress(from) }
        assertThat(selection.keys).containsExactlyElementsIn(keys(1..1))
        touch { moveTo(far) }
        assertThat(selection.keys).containsExactlyElementsIn(keys(1..8))
        touch { moveTo(back) }
        assertThat(selection.keys).containsExactlyElementsIn(keys(1..4))
        touch { up() }
        assertThat(selection.keys).containsExactlyElementsIn(keys(1..4))
        assertThat(opened).isNull()
        assertThat(grid.firstVisibleItemIndex).isEqualTo(0)
    }

    @Test fun whatArrivesOrLeavesAboveDuringADragChangesNothingTheFingerDidNotPass() {
        start()
        val passed = keys(1..8)
        val (from, far, back) = Triple(at(1), at(8), at(4))
        touch { longPress(from) }
        touch { moveTo(back) }
        // A sync: a newer day of six, above everything on screen.
        ui = GalleryUi(layout(GallerySamples.big(606), byMonth = false))
        settle()
        assertThat(grid.firstVisibleItemIndex).isGreaterThan(0)
        touch { moveTo(far) }
        assertThat(selection.keys).containsExactlyElementsIn(passed)
        touch { moveTo(back) }
        assertThat(selection.keys).containsExactlyElementsIn(passed.take(4))
        // The shot the drag started on is gone: the range stays as it was.
        ui = GalleryUi(layout(GallerySamples.big(606).filterNot { it.key == passed.first() }, byMonth = false))
        settle()
        touch { moveTo(far) }
        assertThat(selection.keys).containsExactlyElementsIn(passed.take(4))
        touch { up() }
    }

    @Test fun aSidewaysDragSelectsOrClearsOnlyWhileSelecting() {
        start()
        val (a, b, c) = Triple(at(0), at(1), at(2))
        fun swipe(from: Offset, to: Offset) = touch { down(from); repeat(8) { moveBy((to - from) / 8f) }; up() }
        swipe(a, c)
        assertThat(selection.active).isFalse()
        selection = GallerySelection(keys(9..9).toSet())
        settle()
        swipe(a, c)
        assertThat(selection.keys).containsExactlyElementsIn(keys(0..2) + keys(9..9))
        swipe(b, c)
        assertThat(selection.keys).containsExactlyElementsIn(keys(0..0) + keys(9..9))
    }

    @Test fun aVerticalDragStillScrollsWhileSelecting() {
        start()
        selection = GallerySelection(keys(0..0).toSet())
        settle()
        val from = at(12)
        touch { down(from); repeat(10) { moveBy(Offset(0f, -60f)) }; up() }
        assertThat(grid.firstVisibleItemIndex).isGreaterThan(0)
        assertThat(selection.keys).containsExactlyElementsIn(keys(0..0))
    }

    @Test fun nearTheEdgeTheGridScrollsAndTheRangeGrows() {
        start()
        val from = at(0)
        // The grid never rests while the finger is at the edge.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("gallery-grid").performTouchInput { longPress(from); moveTo(Offset(center.x, height - 4f)) }
        val onScreen = selection.keys.size
        compose.mainClock.advanceTimeBy(1500)
        assertThat(grid.firstVisibleItemIndex).isGreaterThan(0)
        assertThat(selection.keys.size).isGreaterThan(onScreen)
        assertThat(selection.keys).containsExactlyElementsIn(keys(0 until selection.keys.size))
        compose.onNodeWithTag("gallery-grid").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        settle()
        val stopped = grid.firstVisibleItemIndex
        compose.mainClock.advanceTimeBy(500)
        settle()
        assertThat(grid.firstVisibleItemIndex).isEqualTo(stopped)
    }

    @Test fun aTapOpensAndAPinchChangesTheDensity() {
        start()
        val p = at(2)
        touch { down(p); up() }
        assertThat(opened).isEqualTo(keys(2..2).single())
        touch {
            down(0, center - Offset(40f, 0f))
            down(1, center + Offset(40f, 0f))
            repeat(10) { updatePointerBy(0, Offset(-12f, 0f)); updatePointerBy(1, Offset(12f, 0f)); move() }
            up(0)
            up(1)
        }
        assertThat(columns).isLessThan(4)
        assertThat(selection.active).isFalse()
    }
}
