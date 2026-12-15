package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/**
 * One option of a single choice: [label], one line of [detail], a check mark at the end on the chosen one; the
 * whole row selects. Put the options in their own [HfpsGroup] with `cardModifier = Modifier.selectableGroup()`.
 */
@Composable
fun HfpsChoiceRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    RowFrame(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        title = label,
        subtitle = detail,
        titleColor = HfpsTheme.colors.cardForeground,
    ) {
        if (selected) {
            Icon(PhosphorRegular.Check, contentDescription = null, tint = HfpsTheme.colors.foreground, modifier = Modifier.size(18.dp))
        } else {
            Spacer(Modifier.size(18.dp))
        }
    }
}
