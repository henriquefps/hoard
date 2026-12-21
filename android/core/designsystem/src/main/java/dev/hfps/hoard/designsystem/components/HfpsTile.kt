package dev.hfps.hoard.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.designsystem.theme.HfpsTileColor

/** A place's tile (a drive, a machine, a favourite): its [icon] in [color] on a tint of the same colour. */
@Composable
fun HfpsTile(icon: ImageVector, modifier: Modifier = Modifier, color: Color = HfpsTheme.colors.primary, size: Dp = 40.dp) {
    Box(modifier.size(size).background(color.copy(alpha = HfpsTileColor.TINT), HfpsTheme.shapes.control), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size / 2), tint = color)
    }
}
