@file:Suppress("MatchingDeclarationName")

package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.icons.PhosphorFill
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/** One row of a [HfpsChecklist]: a stable [key] (test tag suffix), its [label] and an optional muted [detail]. */
data class ChecklistItem<K>(val key: K, val label: String, val detail: String? = null)

/**
 * A chooser of several items (what to include, what to delete), for an [HfpsBottomSheet]: one [HfpsGroup] under the
 * eyebrow [title] with an "all" row that ticks or clears everything and one row per item (the whole row toggles, the
 * check box at its end), then Cancel / [confirm] (disabled while nothing is ticked). Stateless: [checked] in,
 * [onCheckedChange] out. Tags: `<tagPrefix>-all`, `<tagPrefix>-<key>`, `<tagPrefix>-confirm`.
 */
@Suppress("LongParameterList")
@Composable
fun <K> HfpsChecklist(
    title: String,
    allLabel: String,
    items: List<ChecklistItem<K>>,
    checked: Set<K>,
    onCheckedChange: (Set<K>) -> Unit,
    confirm: String,
    cancel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "checklist",
) {
    val all = items.all { it.key in checked }
    Column(modifier.navigationBarsPadding()) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            HfpsGroup(title = title) {
                CheckRow(allLabel, null, all, "$tagPrefix-all", emphasised = true) {
                    onCheckedChange(if (all) emptySet() else items.mapTo(LinkedHashSet()) { it.key })
                }
                for (item in items) {
                    CheckRow(item.label, item.detail, item.key in checked, "$tagPrefix-${item.key}") {
                        onCheckedChange(if (item.key in checked) checked - item.key else checked + item.key)
                    }
                }
            }
        }
        HfpsSheetActions {
            SecondaryButton(cancel, onCancel)
            PrimaryButton(
                text = confirm,
                onClick = onConfirm,
                enabled = checked.isNotEmpty(),
                modifier = Modifier.testTag("$tagPrefix-confirm"),
            )
        }
    }
}

@Composable
private fun CheckRow(
    label: String,
    detail: String?,
    checked: Boolean,
    tag: String,
    emphasised: Boolean = false,
    onToggle: () -> Unit,
) {
    val colors = HfpsTheme.colors
    RowFrame(
        modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }).testTag(tag),
        title = label,
        subtitle = detail,
        titleColor = colors.cardForeground,
        titleWeight = if (emphasised) FontWeight.Medium else null,
    ) {
        Icon(
            imageVector = if (checked) PhosphorFill.CheckSquare else PhosphorRegular.Square,
            contentDescription = null,
            tint = if (checked) colors.primary else colors.mutedForeground,
            modifier = Modifier.size(20.dp),
        )
    }
}
