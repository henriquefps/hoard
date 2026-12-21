package dev.hfps.hoard.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * The seven colours a person can give an item (a machine) to tell it from the others, the same in every palette. Each
 * has a light and a dark value, readable (3:1) as an icon on its own [TINT] over the card (`HfpsTileColorTest`).
 */
enum class HfpsTileColor(val id: String, val light: Color, val dark: Color) {
    Blue("blue", Color(0xFF3B6FE0), Color(0xFF7DA2F5)),
    Violet("violet", Color(0xFF7C5CD6), Color(0xFFAB93F0)),
    Rose("rose", Color(0xFFD6457A), Color(0xFFF082A8)),
    Green("green", Color(0xFF1F8A4C), Color(0xFF5CC98A)),
    Amber("amber", Color(0xFFA86A00), Color(0xFFE8AE45)),
    Teal("teal", Color(0xFF0F807A), Color(0xFF4CC4BD)),
    Slate("slate", Color(0xFF64748B), Color(0xFF9AA9BE)),
    ;

    companion object {
        /** How much of the icon's colour its tile's background has. */
        const val TINT = 0.14f

        /** The colour with this id in the current theme; `primary` for null or an unknown id. */
        @Composable
        @ReadOnlyComposable
        fun of(id: String?): Color {
            val color = entries.firstOrNull { it.id == id } ?: return HfpsTheme.colors.primary
            return if (HfpsTheme.colors.isDark) color.dark else color.light
        }
    }
}
