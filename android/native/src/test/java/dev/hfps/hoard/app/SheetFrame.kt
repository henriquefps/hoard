package dev.hfps.hoard.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.hfps.hoard.app.ui.common.HoardDialog
import dev.hfps.hoard.designsystem.components.DestructiveButton
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.SecondaryButton
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/*
 * Sheets and confirmations as the app opens them (a bottom sheet on phones, a centred dialog from 840dp), over an
 * empty screen. They open windows of their own: capture them with `captureScreenRoboImage`.
 */

/** A sheet ([HfpsBottomSheet]) with its [title] and [subtitle]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetFrame(title: String? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(HfpsTheme.colors.background))
    HfpsBottomSheet(onDismissRequest = {}, title = title, subtitle = subtitle, content = content)
}

/** A confirmation ([HoardDialog]): [title], the body, [dismiss] and the [confirm] button, red when [destructive]. */
@Composable
fun ConfirmFrame(
    title: String,
    confirm: String?,
    destructive: Boolean = false,
    dismiss: String? = null,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(HfpsTheme.colors.background))
    HoardDialog(
        title = title,
        subtitle = subtitle,
        onDismiss = {},
        confirm = { confirm?.let { if (destructive) DestructiveButton(it, {}) else PrimaryButton(it, {}) } },
        dismiss = { SecondaryButton(dismiss ?: stringResource(R.string.t_common_cancel), {}) },
        content = content,
    )
}
