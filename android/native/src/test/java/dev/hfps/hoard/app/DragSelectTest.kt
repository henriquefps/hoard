package dev.hfps.hoard.app

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.ui.common.DragCell
import dev.hfps.hoard.app.ui.common.DragSelection
import dev.hfps.hoard.app.ui.common.cellAt
import dev.hfps.hoard.app.ui.common.edgeSpeed
import org.junit.Test

/** The pure model of drag to select (ADR 0026 A). */
class DragSelectTest {
    /** Index 0 and 5 are day headers; the others are photos "p<index>". */
    private val keyAt = { i: Int -> if (i == 0 || i == 5) null else "p$i" }

    private fun drag(before: Set<String> = emptySet(), anchor: Int, select: Boolean = true) = DragSelection(before, anchor, select, keyAt)

    @Test fun theRangeGrowsShrinksAndCrossesTheAnchor() {
        val d = drag(anchor = 3)
        assertThat(d.selection).containsExactly("p3")
        // Over a header: it is not selectable and does not tick.
        assertThat(d.moveTo(7)).isEqualTo(3)
        assertThat(d.selection).containsExactly("p3", "p4", "p6", "p7")
        assertThat(d.moveTo(4)).isEqualTo(0)
        assertThat(d.selection).containsExactly("p3", "p4")
        assertThat(d.moveTo(1)).isEqualTo(2)
        assertThat(d.selection).containsExactly("p1", "p2", "p3")
    }

    @Test fun whatWasSelectedBeforeStays() {
        val d = drag(setOf("p4", "p9"), anchor = 2)
        d.moveTo(6)
        assertThat(d.selection).containsExactly("p2", "p3", "p4", "p6", "p9")
        d.moveTo(2)
        assertThat(d.selection).containsExactly("p2", "p4", "p9")
    }

    @Test fun aClearingDragGivesBackWhatItLeaves() {
        val d = drag(setOf("p1", "p2", "p3", "p9"), anchor = 1, select = false)
        d.moveTo(3)
        assertThat(d.selection).containsExactly("p9")
        d.moveTo(2)
        assertThat(d.selection).containsExactly("p3", "p9")
    }

    /** Three columns of 100 px: header 0 (40 px), 1 2 3 / 4 (its line ends empty), header 5 (40 px), 6 7. */
    private fun cell(i: Int, col: Int, top: Float) = DragCell(i, col * 100f, top, col * 100f + 98, top + 98)
    private val cells = listOf(cell(1, 0, 40f), cell(2, 1, 40f), cell(3, 2, 40f), cell(4, 0, 140f), cell(6, 0, 280f), cell(7, 1, 280f))

    @Test fun theFingerReachesTheItemUnderItOrTheNearestInReadingOrder() {
        assertThat(cellAt(cells, Offset(150f, 90f), anchor = 1)).isEqualTo(2)
        assertThat(cellAt(cells, Offset(150f, 90f), anchor = 7)).isEqualTo(2)
        // The empty end of a line and the header under it.
        assertThat(cellAt(cells, Offset(250f, 190f), anchor = 2)).isEqualTo(4)
        assertThat(cellAt(cells, Offset(50f, 260f), anchor = 2)).isEqualTo(4)
        // The same header coming from below.
        assertThat(cellAt(cells, Offset(50f, 260f), anchor = 7)).isEqualTo(6)
        // Above everything and past everything.
        assertThat(cellAt(cells, Offset(50f, -20f), anchor = 4)).isEqualTo(1)
        assertThat(cellAt(cells, Offset(290f, 900f), anchor = 4)).isEqualTo(7)
        assertThat(cellAt(emptyList(), Offset.Zero, anchor = 4)).isNull()
    }

    @Test fun theListScrollsFasterCloserToTheEdge() {
        fun speed(y: Float) = edgeSpeed(y, height = 1000f, zone = 100f, max = 500f)
        assertThat(speed(500f)).isEqualTo(0f)
        assertThat(speed(100f)).isEqualTo(0f)
        assertThat(speed(50f)).isEqualTo(-250f)
        assertThat(speed(-30f)).isEqualTo(-500f)
        assertThat(speed(925f)).isEqualTo(125f)
        assertThat(speed(1200f)).isEqualTo(500f)
    }
}
