package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/**
 * [HfpsGroupedScaffold] for long lists (transfers, trash, backup folders): the same top bar, [intro] and width, with a
 * lazy body. Fill it with [hfpsGroup] / [hfpsGroupItems] and plain `item {}`s.
 */
@Composable
fun HfpsLazyGroupedScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    state: LazyListState = rememberLazyListState(),
    listModifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HfpsTheme.colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
    ) {
        topBar()
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
            LazyColumn(
                listModifier.widthIn(max = GroupedMaxWidth).fillMaxSize(),
                state = state,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp + bottom + LocalBottomCover.current),
            ) {
                if (intro != null) item("intro") { HfpsIntro(intro) }
                content()
            }
        }
    }
}

/** One [HfpsGroup] as a single lazy item (a short group inside a long list). */
fun LazyListScope.hfpsGroup(
    key: Any? = null,
    title: String? = null,
    footnote: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    item(key) { HfpsGroup(modifier = modifier, title = title, footnote = footnote, content = content) }
}

/**
 * A long [HfpsGroup] as lazy items, one per row: the eyebrow [title] (or its 16dp gap), the rows on one card with
 * hairlines between them from [dividerInset] (where the row text starts), and the [footnote].
 */
fun <T> LazyListScope.hfpsGroupItems(
    items: List<T>,
    key: ((T) -> Any)? = null,
    title: String? = null,
    footnote: String? = null,
    dividerInset: Dp = RowPadding,
    header: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    item(contentType = "group-title") {
        when {
            header != null -> header()
            title != null -> Eyebrow(title, Modifier.padding(start = RowPadding, end = RowPadding, top = 20.dp, bottom = 6.dp))
            else -> Spacer(Modifier.height(16.dp))
        }
    }
    itemsIndexed(items, key = key?.let { k -> { _: Int, item: T -> k(item) } }) { i, item ->
        Box(Modifier.groupSegment(first = i == 0, last = i == items.lastIndex, dividerInset)) { row(item) }
    }
    if (footnote != null) item(contentType = "group-footnote") { HfpsFootnote(footnote) }
}

/** One row's slice of a group's card: its background, the card's border on its sides, and the divider above it. */
@Composable
private fun Modifier.groupSegment(first: Boolean, last: Boolean, dividerInset: Dp): Modifier {
    val c = HfpsTheme.colors
    val r = 12.dp
    val shape = RoundedCornerShape(
        topStart = if (first) r else 0.dp,
        topEnd = if (first) r else 0.dp,
        bottomStart = if (last) r else 0.dp,
        bottomEnd = if (last) r else 0.dp,
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return fillMaxWidth()
        .clipToBounds()
        .drawWithContent {
            drawContent()
            val s = 1.dp.toPx()
            // The card's outline, drawn past this slice's top and bottom where the card goes on (clipped away there).
            val past = r.toPx() + 2 * s
            val top = if (first) 0f else -past
            val bottom = if (last) size.height else size.height + past
            drawRoundRect(
                c.hairline,
                topLeft = Offset(s / 2, top + s / 2),
                size = Size(size.width - s, bottom - top - s),
                cornerRadius = CornerRadius(r.toPx() - s / 2),
                style = Stroke(s),
            )
            if (!first) {
                val inset = dividerInset.toPx()
                val (from, to) = if (rtl) 0f to size.width - inset else inset to size.width
                drawLine(c.hairline, Offset(from, s / 2), Offset(to, s / 2), s)
            }
        }
        .background(c.card, shape)
        .clip(shape)
}
