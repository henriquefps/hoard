package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/** The widest a grouped screen's content grows on tablets; centred beyond it. */
val GroupedMaxWidth = 640.dp

/** Start padding of a row's content inside its group, and the inset of a divider under a row without an icon. */
val RowPadding = 15.dp

/**
 * The settings-style page (`settings/GUIDE.md`): the [topBar] and a scrolling body on `background` with the page's
 * one-line [intro] (what the page is for) and its [HfpsGroup]s. Use it for settings, their screens and any list of
 * choices or actions.
 */
@Composable
fun HfpsGroupedScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HfpsTheme.colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
    ) {
        topBar()
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = GroupedMaxWidth)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            ) {
                if (intro != null) HfpsIntro(intro)
                content()
            }
        }
    }
}

/** A page's or sheet's one line under its title saying what it is for. */
@Composable
fun HfpsIntro(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 2.dp), style = HfpsTheme.typography.ui, color = HfpsTheme.colors.mutedForeground)
}

/**
 * One group: an optional eyebrow [title] (with an optional [action] at its end, e.g. "Add all"), a card of rows
 * with hairlines between them, inset under the text, and an optional [footnote] explaining the group. Its
 * children are rows ([HfpsListRow], [HfpsChoiceRow], [HfpsSwitchRow]) or any content; the group draws the
 * dividers. For a single choice, pass `Modifier.selectableGroup()` as [cardModifier].
 */
@Composable
fun HfpsGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    footnote: String? = null,
    action: (@Composable () -> Unit)? = null,
    cardModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = HfpsTheme.colors
    Column(modifier.fillMaxWidth()) {
        when {
            title != null && action != null -> Row(
                Modifier.fillMaxWidth().padding(start = RowPadding, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Eyebrow(title, Modifier.weight(1f), maxLines = 2)
                action()
            }
            title != null -> Eyebrow(title, Modifier.padding(start = RowPadding, end = RowPadding, top = 20.dp, bottom = 6.dp))
            else -> Spacer(Modifier.height(16.dp))
        }
        Surface(
            modifier = cardModifier.fillMaxWidth(),
            shape = HfpsTheme.shapes.group,
            color = c.card,
            contentColor = c.cardForeground,
            border = BorderStroke(1.dp, c.hairline),
        ) {
            DividedColumn(content)
        }
        if (footnote != null) HfpsFootnote(footnote)
    }
}

/** A muted note under a group, explaining it. */
@Composable
fun HfpsFootnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = RowPadding, end = RowPadding, top = 6.dp),
        style = HfpsTheme.typography.small,
        color = HfpsTheme.colors.mutedForeground,
    )
}

/** Where a row's divider starts: rows set it to where their text starts (after an icon). */
internal class DividerInset(val inset: Dp) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@DividerInset
}

/** A column that draws a hairline above every child but the first, from the child's [DividerInset] to the end. */
@Composable
private fun DividedColumn(content: @Composable () -> Unit) {
    val lines = remember { ArrayList<Pair<Int, Int>>() } // (y, inset px) of each divider, written by the layout
    val color = HfpsTheme.colors.hairline
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        content = content,
        modifier = Modifier.drawWithContent {
            drawContent()
            val stroke = 1.dp.toPx()
            for ((y, inset) in lines) {
                val (from, to) = if (rtl) 0f to size.width - inset else inset.toFloat() to size.width
                drawLine(color, Offset(from, y + stroke / 2), Offset(to, y + stroke / 2), stroke)
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val insets = measurables.map { ((it.parentData as? DividerInset)?.inset ?: RowPadding).roundToPx() }
        layout(constraints.maxWidth, placeables.sumOf { it.height }) {
            lines.clear()
            var y = 0
            placeables.forEachIndexed { i, p ->
                if (y > 0 && p.height > 0) lines += y to insets[i]
                p.placeRelative(0, y)
                y += p.height
            }
        }
    }
}
