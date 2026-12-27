package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex

@Immutable
data class MinimalTone(
    val paint: MinimalPaint,
    val ink: Color,
    val muted: Color,
    val soft: Color,
) {
    /** The main color of [paint], for what has to blend into it */
    val background: Color get() = paint.colors.first().copy(alpha = 1f)
    val isDark: Boolean get() = ink.luminance() > background.luminance()
}

/** Drawn in the settings where the wallpaper would show through */
internal val WallpaperStandIn = Brush.linearGradient(listOf(Color(0xFF2F6FB0), Color(0xFFE08A5B), Color(0xFF4B3A6B)))

/** Variable font, FontWeight 100..900 in steps of 100. */
val MinimalFontFamily = GoogleSansFlex(emptyMap())
