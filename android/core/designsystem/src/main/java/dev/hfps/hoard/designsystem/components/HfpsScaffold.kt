package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.MutableWindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import kotlin.math.roundToInt

/**
 * How much of the bottom of the content the bars floating over it cover (the phone's navigation pill). The content goes
 * behind them, and a list adds this to the end of its padding, so its last item scrolls to above them.
 */
@Suppress("CompositionLocalAllowlist")
val LocalBottomCover = compositionLocalOf { 0.dp }

/**
 * The hfps shell: the fixed [topBar] (56dp on `background`, below the status bar and cutout) and ONE card that
 * fills the rest with an 8dp margin at the sides and bottom (plus the navigation bar inset), rounded 16dp, hairline
 * border. Content scrolls inside the card; the screen never does. Edge-to-edge: the caller enables it
 * (`enableEdgeToEdge()`) and this scaffold consumes the system-bar and cutout insets.
 *
 * With a [header] state the top bar collapses while the card's content scrolls down and comes back as soon as it
 * scrolls up (quick return, Hoard 1.9.1's compact-header rule: the content gets the space).
 *
 * Not [framed]: no card, the content goes edge to edge on `background` (a long list, like a folder).
 */
@Composable
fun HfpsScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    header: CollapsingHeaderState? = null,
    framed: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HfpsTheme.colors.background)
            .let { if (header != null) it.nestedScroll(header.connection) else it }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            if (header == null) {
                topBar()
            } else {
                Box(
                    Modifier
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            header.limit = placeable.height.toFloat()
                            val offset = header.offset.coerceIn(-header.limit, 0f).roundToInt()
                            layout(placeable.width, placeable.height + offset) { placeable.place(0, offset) }
                        },
                ) { topBar() }
            }
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .then(if (framed) Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp) else Modifier),
            shape = if (framed) HfpsTheme.shapes.card else RectangleShape,
            color = if (framed) HfpsTheme.colors.card else HfpsTheme.colors.background,
            contentColor = if (framed) HfpsTheme.colors.cardForeground else HfpsTheme.colors.foreground,
            border = if (framed) BorderStroke(1.dp, HfpsTheme.colors.hairline) else null,
        ) {
            Box(content = content)
        }
    }
}

/**
 * The shell of a photo grid: the fixed [topBar], then [content] edge to edge on `background`, with no card and no
 * margin. The padding given to [content] is what is left of the system's bottom inset (none over a bottom bar) and
 * [LocalBottomCover]: a grid takes it as `contentPadding`, so photos scroll under the gesture bar and the navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HfpsMediaScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    val left = remember(bottom) { MutableWindowInsets(bottom) }
    Column(
        modifier
            .fillMaxSize()
            .background(HfpsTheme.colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .onConsumedWindowInsetsChanged { left.insets = bottom.exclude(it) },
    ) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) { topBar() }
        // Read at layout, not here: what is left of the inset is known after the composition that changes it, and a grid
        // at its end would jump by the inset (next to the rail, when a selection's bar leaves).
        val padding = left.add(WindowInsets(bottom = LocalBottomCover.current)).asPaddingValues()
        Box(Modifier.weight(1f).fillMaxWidth()) { content(padding) }
    }
}

/** How far the collapsing top bar of an [HfpsScaffold] is hidden: [offset] from 0 (shown) to -[limit] (hidden). */
@Stable
class CollapsingHeaderState {
    var offset by mutableFloatStateOf(0f)
        internal set
    var limit by mutableFloatStateOf(0f)
        internal set

    /** Takes the scroll first: scrolling down hides the bar before the list moves, scrolling up shows it again. */
    internal val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y == 0f || limit == 0f) return Offset.Zero
            val before = offset
            offset = (offset + available.y).coerceIn(-limit, 0f)
            return Offset(0f, offset - before)
        }
    }
}

@Composable
fun rememberCollapsingHeaderState(): CollapsingHeaderState = remember { CollapsingHeaderState() }
