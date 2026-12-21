package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import androidx.compose.ui.platform.LocalConfiguration

/**
 * hfps bottom sheet for choosers, action menus and confirmations on phones (Orca Agents' sheet): a 36x4 handle,
 * 16dp top radius, the `background` surface with 16dp sides, an optional [title] (17sp semibold) and muted
 * [subtitle], then the [content]: [HfpsGroup]s of rows (a destructive one last, alone) or an [HfpsIntro] and
 * [HfpsSheetActions]. Material's sheet tracks the finger and flings with velocity; dismiss by drag, scrim tap or back.
 *
 * It opens fully expanded, with no half-height stop (`skipPartiallyExpanded`), so **one back always closes it**.
 * With a half-height stop, Material's sheet takes back from the expanded state as "collapse to half" whenever the
 * content is taller than half the window: a sheet whose content grows after it opened (details that load after it opens)
 * gains that stop while expanded, and on a shorter window (a phone at 450 dpi, a larger font) back only collapsed it.
 *
 * On wide windows (tablets, unfolded foldables, >= [DialogMinWidth]) the same content opens as a centred dialog
 * (hfps: drawers on phones, dialogs on tablets): a bottom drawer across a 1280dp screen is far from the hand
 * and stretches the form.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HfpsBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = HfpsTheme.typography.title.copy(fontSize = 17.sp),
                    color = HfpsTheme.colors.foreground,
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 4.dp).semantics { heading() },
                )
            }
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = HfpsTheme.typography.small,
                    color = HfpsTheme.colors.mutedForeground,
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp),
                )
            }
            content()
        }
    }
    val density = LocalDensity.current
    // The window's width; before the window is measured (and under Robolectric) it is 0: the configuration's then.
    val container = LocalWindowInfo.current.containerSize.width
    val width = if (container > 0) with(density) { container.toDp() } else LocalConfiguration.current.screenWidthDp.dp
    val wide = width >= DialogMinWidth
    if (wide) {
        Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                shape = HfpsTheme.shapes.card,
                color = HfpsTheme.colors.background,
                contentColor = HfpsTheme.colors.cardForeground,
                modifier = modifier
                    .widthIn(max = DialogMaxWidth)
                    .padding(24.dp),
            ) {
                Column(Modifier.padding(top = 16.dp), content = body)
            }
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = HfpsTheme.shapes.sheet,
        containerColor = HfpsTheme.colors.background,
        contentColor = HfpsTheme.colors.cardForeground,
        dragHandle = {
            val c = HfpsTheme.colors
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .size(36.dp, 4.dp)
                    .background(lerp(c.card, c.mutedForeground, 0.45f), RoundedCornerShape(2.dp)),
            )
        },
        content = body,
    )
}

/** A sheet's buttons, at its end: the cancel ([SecondaryButton]) first, the confirm last. */
@Composable
fun HfpsSheetActions(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        content = content,
    )
}

/** From this window width the sheet is a dialog (use the same breakpoint for tablet layouts). */
val DialogMinWidth = 840.dp
private val DialogMaxWidth = 560.dp
