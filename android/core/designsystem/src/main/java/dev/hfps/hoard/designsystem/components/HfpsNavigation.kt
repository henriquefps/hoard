package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import dev.hfps.hoard.designsystem.theme.HfpsTileColor

/** One destination of the app's main navigation: [icon] (regular) and [selectedIcon] (fill) with a [label]. */
data class HfpsDestination(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/** What floats over the content: nearly opaque `card`, a hairline and a soft shadow. Touches do not go through it. */
@Composable
fun HfpsFloatingSurface(shape: Shape, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = HfpsTheme.colors
    Surface(modifier, shape = shape, color = c.card.copy(alpha = 0.98f), contentColor = c.cardForeground, border = BorderStroke(1.dp, c.hairline), shadowElevation = 6.dp, content = content)
}

/** The gap around an [HfpsNavigationPill]. */
val NavigationPillMargin = 8.dp

/**
 * The navigation of a phone in portrait: a pill as wide as its [destinations], centred over the content and above the
 * system inset (which it applies itself), each destination an icon and its label side by side, the active one on a
 * tint of `primary` with its fill icon. All labels have one size, which goes down with large fonts (never under 12 dp)
 * before one is cut.
 */
@Composable
fun HfpsNavigationPill(
    destinations: List<HfpsDestination>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = HfpsTheme.colors
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(NavigationPillMargin),
        contentAlignment = Alignment.Center,
    ) {
        val measurer = rememberTextMeasurer()
        val style = HfpsTheme.typography.uiMedium
        val density = LocalDensity.current
        val room = maxWidth - PILL_PADDING * 2 - (TAB_PADDING * 2 + ICON_SIZE + ICON_GAP) * destinations.size
        val labelSize = remember(destinations.map { it.label }, room, density, style) {
            with(density) {
                val labels = destinations.fold(0.dp) { sum, d -> sum + measurer.measure(d.label, style, softWrap = false).size.width.toDp() + 1.dp }
                val full = style.fontSize.toDp()
                (full * (room / labels).coerceAtMost(1f)).coerceAtLeast(minOf(full, 12.dp)).toSp()
            }
        }
        HfpsFloatingSurface(CircleShape) {
            Row(Modifier.padding(PILL_PADDING).selectableGroup()) {
                destinations.forEachIndexed { index, destination ->
                    val active = index == selected
                    Row(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(if (active) c.primary.copy(alpha = HfpsTileColor.TINT) else Color.Transparent)
                            .selectable(active, role = Role.Tab, onClick = { onSelect(index) })
                            .padding(horizontal = TAB_PADDING),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
                    ) {
                        Icon(
                            if (active) destination.selectedIcon else destination.icon,
                            contentDescription = null,
                            Modifier.size(ICON_SIZE),
                            tint = if (active) c.primary else c.mutedForeground,
                        )
                        Text(destination.label, style = style.copy(fontSize = labelSize), color = if (active) c.foreground else c.mutedForeground, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private val PILL_PADDING = 4.dp
private val TAB_PADDING = 14.dp
private val ICON_SIZE = 24.dp
private val ICON_GAP = 8.dp

/**
 * The row of a bottom bar: 56 dp, more when a label wraps, on `background`, over the system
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
