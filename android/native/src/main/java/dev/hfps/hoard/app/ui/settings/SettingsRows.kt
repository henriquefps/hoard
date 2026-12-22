package dev.hfps.hoard.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.ui.common.ConfirmDialog
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.designsystem.components.HfpsChoiceRow
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.components.RowPadding
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/*
 * The rows of Settings (ADR 0026 E): a title with its value at the end. What is worth explaining is in the sheet the row
 * opens, where the user decides.
 */

/**
 * A single choice: its [title] and the chosen option; a tap opens a sheet with the [options], [hint] over them and a
 * [detail] under those whose name is not enough. A tap on one applies it and closes the sheet. [busy] takes the value's
 * place while a choice is being applied.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    detail: @Composable (T) -> String? = { null },
    busy: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    HfpsListRow(
        title = title,
        value = busy ?: label(selected),
        mark = RowMark.Screen,
        onClick = if (busy != null) null else ({ open = true }),
        modifier = modifier,
    )
    if (open) {
        HfpsBottomSheet(onDismissRequest = { open = false }, title = title, subtitle = hint) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).semantics { testTagsAsResourceId = true }) {
                HfpsGroup(cardModifier = Modifier.selectableGroup()) {
                    options.forEach { option ->
                        HfpsChoiceRow(
                            label = label(option),
                            detail = detail(option),
                            selected = option == selected,
                            onSelect = {
                                open = false
                                onSelect(option)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** An access Android gives Hoard: "Allowed" or "Not allowed"; its sheet says what that means and opens Android's screen. */
@Composable
fun AccessRow(title: String, allowed: Boolean, explanation: String, onOpen: () -> Unit, modifier: Modifier = Modifier) =
    AccessRow(title, stringResource(if (allowed) R.string.settings_allowed else R.string.settings_not_allowed), explanation, onOpen, modifier)

/** The same under another name: what the access changes here ([title], [value]); the sheet is the access's ([sheetTitle]). */
@Composable
fun AccessRow(title: String, value: String, explanation: String, onOpen: () -> Unit, modifier: Modifier = Modifier, sheetTitle: String = title) {
    var open by remember { mutableStateOf(false) }
    HfpsListRow(
        title = title,
        value = value,
        mark = RowMark.Screen,
        onClick = { open = true },
        modifier = modifier,
    )
    if (open) {
        ConfirmDialog(
            title = sheetTitle,
            body = explanation,
            confirmLabel = stringResource(R.string.t_storage_access_open_settings),
            onDismiss = { open = false },
            onConfirm = { onOpen() },
        )
    }
}

/** The one sentence a page may keep under a group: what is exposed, or what is broken or needs an action now. */
@Composable
fun SettingsWarning(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(start = RowPadding, end = RowPadding, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(PhosphorRegular.Warning, contentDescription = null, tint = HfpsTheme.colors.warning, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Text(text, style = HfpsTheme.typography.small, color = HfpsTheme.colors.foreground)
    }
}
