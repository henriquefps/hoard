package dev.hfps.hoard.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hfps.hoard.designsystem.theme.HfpsTheme

/**
 * A bottom sheet as HfpsBottomSheet draws it (handle, `background` surface, 16dp sides, [title] and [subtitle]), in the
 * root window: the real sheet opens its own window, which the root capture misses.
 */
@Composable
fun SheetFrame(title: String? = null, subtitle: String? = null, content: @Composable () -> Unit) {
    val c = HfpsTheme.colors
    Box(Modifier.fillMaxSize().background(c.foreground.copy(alpha = 0.32f)), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().background(c.background, HfpsTheme.shapes.sheet).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 4.dp).background(lerp(c.card, c.mutedForeground, 0.45f), RoundedCornerShape(2.dp)))
            }
            if (title != null) Text(title, Modifier.padding(start = 2.dp, top = 4.dp), style = HfpsTheme.typography.title.copy(fontSize = 17.sp), color = c.foreground)
            if (subtitle != null) Text(subtitle, Modifier.padding(start = 2.dp, top = 2.dp), style = HfpsTheme.typography.small, color = c.mutedForeground)
            content()
        }
    }
}
