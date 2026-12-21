package dev.hfps.hoard.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.hfps.hoard.designsystem.theme.HfpsPalette
import dev.hfps.hoard.designsystem.theme.HfpsTileColor
import dev.hfps.hoard.designsystem.theme.hfpsColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** ADR 0026 C: every tile icon reads (WCAG 3:1) on its own tint, on the card and on the background, in every palette. */
class HfpsTileColorTest {
    @Test fun iconsReadOnTheirOwnTint() {
        for (palette in HfpsPalette.entries) for (dark in listOf(false, true)) {
            val theme = hfpsColors(palette, dark, wideGamut = false)
            val icons = HfpsTileColor.entries.associate { it.id to if (dark) it.dark else it.light } + ("primary" to theme.primary)
            for ((name, icon) in icons) for (surface in listOf(theme.card, theme.background)) {
                val ratio = contrast(icon, icon.copy(alpha = HfpsTileColor.TINT).compositeOver(surface))
                assertTrue("$name, ${palette.id}, dark=$dark: $ratio", ratio >= 3f)
            }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }
}
