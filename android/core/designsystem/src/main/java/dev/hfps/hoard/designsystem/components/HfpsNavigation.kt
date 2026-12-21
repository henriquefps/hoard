package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/** One destination of the app's main navigation: [icon] (regular) and [selectedIcon] (fill) with a [label]. */
data class HfpsDestination(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/**
 * The bottom navigation of a phone in portrait: our own 56 dp row on `background` like the top bar (chrome), each
 * destination a 24 dp icon over a 12 sp label, the active one in `primary` with its fill icon. Applies the
 * navigation-bar inset itself.
 */
@Composable
fun HfpsNavigationBar(
    destinations: List<HfpsDestination>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BottomRow(destinations.map { it.label }, modifier.selectableGroup()) { labelSize, places ->
        destinations.forEachIndexed { index, destination ->
            val active = index == selected
            LabelledIcon(
                icon = if (active) destination.selectedIcon else destination.icon,
                label = destination.label,
                labelSize = labelSize,
                tint = if (active) HfpsTheme.colors.primary else HfpsTheme.colors.mutedForeground,
                modifier = Modifier.width(places[index]).selectable(active, role = Role.Tab, onClick = { onSelect(index) }),
            )
        }
    }
}

/**
 * The row of a bottom bar (navigation, actions): 56 dp, more when a label wraps, on `background`, over the system
 * inset. [content] gets one label size for all of its [labels] and the width of each item: equal places (at most
 * [maxPlace]), or, when a word is wider than that, each as wide as its longest word needs. With large fonts the size
 * goes down until every word fits whole, never under 12 dp.
 */
@Composable
internal fun BottomRow(labels: List<String>, modifier: Modifier = Modifier, maxPlace: Dp = Dp.Infinity, content: @Composable (labelSize: TextUnit, places: List<Dp>) -> Unit) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(HfpsTheme.colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    ) {
        val measurer = rememberTextMeasurer()
        val style = barLabelStyle()
        val density = LocalDensity.current
        val room = maxWidth
        val (size, places) = remember(labels, room, maxPlace, density, style) {
            with(density) {
                val words = labels.map { label -> label.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width.toDp() } }
                val equal = minOf(room / labels.size, maxPlace)
                fun needs(scale: Float) = words.map { maxOf(it * scale + LABEL_PADDING * 2, 48.dp) }
                val full = style.fontSize.toDp()
                val scales = generateSequence(1f) { it - 0.05f }.takeWhile { full * it > 12.dp } + (12.dp / full).coerceAtMost(1f)
                val scale = scales.first { s -> needs(s).fold(0.dp, Dp::plus) <= room || full * s <= 12.dp }
                val needed = needs(scale)
                val spare = ((room - needed.fold(0.dp, Dp::plus)) / labels.size).coerceAtLeast(0.dp)
                (full * scale).toSp() to if (needed.all { it <= equal }) labels.map { equal } else needed.map { it + spare }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { content(size, places) }
    }
}

private val LABEL_PADDING = 2.dp

@Composable
private fun barLabelStyle() = HfpsTheme.typography.uiMedium.copy(fontSize = 12.sp, lineHeight = 1.33.em)

/** A bottom bar's item: a 24 dp icon over its label. */
@Composable
internal fun LabelledIcon(icon: ImageVector, label: String, labelSize: TextUnit, tint: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.heightIn(min = 56.dp).padding(horizontal = LABEL_PADDING, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(24.dp), tint = tint)
        Text(
            label,
            style = barLabelStyle().copy(fontSize = labelSize),
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The same navigation as a rail at the start edge: tablets, and short screens (a phone in landscape, Hoard 1.9.1's
 * `short` rule: viewport 500dp tall or less), where a bottom bar would take height the content needs.
 */
@Composable
fun HfpsNavigationRail(
    destinations: List<HfpsDestination>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HfpsTheme.colors
    NavigationRail(
        modifier = modifier,
        containerColor = colors.background,
        contentColor = colors.mutedForeground,
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        destinations.forEachIndexed { index, destination ->
            val active = index == selected
            NavigationRailItem(
                selected = active,
                onClick = { onSelect(index) },
                icon = { Icon(if (active) destination.selectedIcon else destination.icon, contentDescription = null) },
                label = { Text(destination.label, style = HfpsTheme.typography.uiMedium) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = colors.primary,
                    selectedTextColor = colors.foreground,
                    indicatorColor = colors.accent,
                    unselectedIconColor = colors.mutedForeground,
                    unselectedTextColor = colors.mutedForeground,
                ),
            )
        }
    }
}
