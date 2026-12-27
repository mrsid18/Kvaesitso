package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex

@Immutable
data class PageTone(
    val paint: PagePaint,
    val ink: Color,
    val muted: Color,
    val soft: Color,
) {
    /** The main color of [paint], for what has to blend into it */
    val background: Color get() = paint.colors.first().copy(alpha = 1f)
    val isDark: Boolean get() = ink.luminance() > background.luminance()
}

/** The colors a layout gives to its pages. Read each time, as they change with the settings and the time of day. */
internal interface PageLook {
    val tone: PageTone
    val backdrop: Modifier
}

/** Drawn in the settings where the wallpaper would show through */
internal val WallpaperStandIn = Brush.linearGradient(listOf(Color(0xFF2F6FB0), Color(0xFFE08A5B), Color(0xFF4B3A6B)))

/** Variable font, FontWeight 100..900 in steps of 100. */
val PageFontFamily = GoogleSansFlex(emptyMap())
