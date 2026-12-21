package dev.hfps.hoard.app.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Messages (ADR 0026 A): one at a time, reached from any screen, and never over a control. The shell shows them above
 * whatever is at the bottom ([MessageHost]); a full-screen viewer shows them itself under its top bar ([MessagePill]).
 */

class Toaster(val host: SnackbarHostState, private val scope: CoroutineScope) {
    private var showing: Job? = null

    /** Viewers on screen that show the messages themselves. */
    internal var pills by mutableIntStateOf(0)

    /** Window tops (px) of the bars that screens keep at their own bottom ([keepMessagesAbove]). */
    internal val bars = mutableStateMapOf<Any, Float>()

    /** Shows [message] now, in the place of the one on screen. */
    fun show(message: String, action: String? = null, long: Boolean = false, onAction: (() -> Unit)? = null) {
        showing?.cancel()
        showing = scope.launch {
            val result = host.showSnackbar(
                message = message,
                actionLabel = action,
                withDismissAction = action == null,
                duration = if (long || action != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }
}

val LocalToaster = staticCompositionLocalOf<Toaster> { error("No Toaster") }

@Composable
fun rememberToaster(host: SnackbarHostState): Toaster {
    val scope = rememberCoroutineScope()
    return remember(host, scope) { Toaster(host, scope) }
}

/**
 * The shell's messages. Placed at the bottom of the screens' area, so they are above the navigation bar, the action
 * bar or the clipboard bar, whichever is there; a screen's own bottom bar ([keepMessagesAbove]) lifts them further.
 */
@Composable
fun MessageHost(toaster: Toaster, modifier: Modifier = Modifier) {
    if (toaster.pills > 0) return
    var bottom by remember { mutableFloatStateOf(0f) }
    val lift = toaster.bars.values.minOrNull()?.let { (bottom - it).coerceAtLeast(0f) } ?: 0f
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().onGloballyPositioned { bottom = it.boundsInWindow().bottom }) {
        SnackbarHost(
            toaster.host,
            Modifier.align(Alignment.BottomCenter).let {
                if (lift > 0f) it.padding(bottom = with(LocalDensity.current) { lift.toDp() }) else it.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            },
        ) { data ->
            Snackbar(data, containerColor = HfpsTheme.colors.foreground, contentColor = HfpsTheme.colors.background, actionColor = HfpsTheme.colors.primary)
        }
    }
}

/** On a bar a screen keeps at its bottom: messages go above it, wherever it is and however tall it gets. */
@Composable
fun Modifier.keepMessagesAbove(): Modifier {
    val toaster = LocalToaster.current
    val key = remember { Any() }
    DisposableEffect(toaster) { onDispose { toaster.bars.remove(key) } }
    return onGloballyPositioned { toaster.bars[key] = it.boundsInWindow().top }
}

/** How long a viewer's message stays (longer when accessibility settings ask for it). */
private const val PILL_MS = 2500L

/**
 * The messages of a full-screen viewer, which puts this directly under its top bar: a one-line pill with its action.
 * While it is on screen the shell shows no message.
 */
@Composable
fun MessagePill(modifier: Modifier = Modifier) {
    val toaster = LocalToaster.current
    DisposableEffect(toaster) {
        toaster.pills++
        onDispose { toaster.pills-- }
    }
    val data = toaster.host.currentSnackbarData ?: return
    val action = data.visuals.actionLabel
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(data) {
        delay(accessibility?.calculateRecommendedTimeoutMillis(PILL_MS, containsText = true, containsControls = action != null) ?: PILL_MS)
        data.dismiss()
    }
    Surface(
        modifier.fillMaxWidth().wrapContentWidth().padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 480.dp).testTag("message-pill"),
        shape = CircleShape,
        color = HfpsTheme.colors.card,
        contentColor = HfpsTheme.colors.cardForeground,
    ) {
        Row(Modifier.padding(start = 16.dp, end = if (action == null) 16.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                data.visuals.message.replace("\n", " · "),
                style = HfpsTheme.typography.uiMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (action != null) TextButton({ data.performAction() }) { Text(action, style = HfpsTheme.typography.uiMedium, color = HfpsTheme.colors.primary, maxLines = 1) }
        }
    }
}
