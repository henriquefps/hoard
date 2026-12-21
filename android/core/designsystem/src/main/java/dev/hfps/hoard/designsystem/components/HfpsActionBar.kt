package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.R
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/** One labelled action of an [HfpsActionBar]. */
data class HfpsAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val tag: String? = null,
)

/**
 * The bottom bar of what is selected: up to four labelled [actions] and, with [more], a "More" menu (its items get a
 * function that closes it). It takes the place of the navigation bar while something is selected, with an
 * [HfpsSelectionBar] at the top. On wide windows the actions stay together in the middle.
 */
@Composable
fun HfpsActionBar(
    actions: List<HfpsAction>,
    modifier: Modifier = Modifier,
    more: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    require(actions.size <= 4) { "An action bar has at most four actions; the others go into More" }
    val c = HfpsTheme.colors
    Column(modifier.fillMaxWidth().background(c.background)) {
        HorizontalDivider(color = c.hairline)
        val moreLabel = stringResource(R.string.hfps_more)
        BottomRow(actions.map { it.label } + listOfNotNull(moreLabel.takeIf { more != null }), maxPlace = 144.dp) { labelSize, places ->
            actions.forEachIndexed { index, action ->
                LabelledIcon(
                    icon = action.icon,
                    label = action.label,
                    labelSize = labelSize,
                    tint = when {
                        !action.enabled -> c.mutedForeground.copy(alpha = 0.6f)
                        action.destructive -> c.destructive
                        else -> c.foreground
                    },
                    modifier = Modifier
                        .width(places[index])
                        .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
                        .let { if (action.tag != null) it.testTag(action.tag) else it },
                )
            }
            if (more != null) {
                var open by remember { mutableStateOf(false) }
                Box(Modifier.width(places.last())) {
                    LabelledIcon(
                        icon = PhosphorRegular.DotsThree,
                        label = moreLabel,
                        labelSize = labelSize,
                        tint = c.foreground,
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.testTag("action-more"),
                    )
                    DropdownMenu(open, { open = false }, containerColor = c.card) { more { open = false } }
                }
            }
        }
    }
}

/** The top bar while selecting: ✕, the count ([title]) with its [detail] (the size, when known), Select all. */
@Composable
fun HfpsSelectionBar(title: String, onClear: () -> Unit, onSelectAll: () -> Unit, modifier: Modifier = Modifier, detail: String? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = TopBarHeight).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        HfpsIconButton(PhosphorRegular.X, stringResource(R.string.hfps_selection_clear), onClear, modifier = Modifier.testTag("selection-clear"))
        Column(Modifier.weight(1f).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { heading() }) {
            Text(title, style = HfpsTheme.typography.title, color = HfpsTheme.colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = HfpsTheme.typography.small, color = HfpsTheme.colors.mutedForeground, maxLines = 1)
        }
        val all = stringResource(R.string.hfps_select_all)
        // With large fonts the words would leave no room for the count.
        if (LocalDensity.current.fontScale > 1.3f) {
            HfpsIconButton(PhosphorRegular.CheckSquare, all, onSelectAll, modifier = Modifier.testTag("select-all"))
        } else {
            GhostButton(all, onSelectAll, modifier = Modifier.testTag("select-all"))
        }
    }
}
