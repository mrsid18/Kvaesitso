package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.locals.LocalDarkTheme

/** The tone of the page that Material components are on, null where they keep their own look. */
internal val LocalPageTone = compositionLocalOf<PageTone?> { null }

/** Gives Material components, like the widgets, the colors and text of a page. */
@Composable
internal fun PageTheme(tone: PageTone, content: @Composable () -> Unit) {
    val base = MaterialTheme.typography
    MaterialTheme(
        colorScheme = remember(tone) { tone.colorScheme() },
        typography = remember(base) { base.forPage() },
    ) {
        CompositionLocalProvider(
            LocalPageTone provides tone,
            LocalDarkTheme provides tone.isDark,
            LocalContentColor provides tone.ink,
            content = content,
        )
    }
}

/** Everything in ink on the page. Containers are opaque, as menus and sheets use them too. */
internal fun PageTone.colorScheme(): ColorScheme {
    fun over(alpha: Float) = ink.copy(alpha = alpha).compositeOver(background)
    val container = over(0.08f)
    return (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink,
        onPrimary = background,
        primaryContainer = container,
        onPrimaryContainer = ink,
        inversePrimary = background,
        secondary = muted,
        onSecondary = background,
        secondaryContainer = container,
        onSecondaryContainer = ink,
        tertiary = ink,
        onTertiary = background,
        tertiaryContainer = container,
        onTertiaryContainer = ink,
        background = background,
        onBackground = ink,
        surface = background,
        onSurface = ink,
        surfaceVariant = container,
        onSurfaceVariant = muted,
        surfaceTint = ink,
        inverseSurface = ink,
        inverseOnSurface = background,
        outline = muted,
        outlineVariant = over(0.2f),
        surfaceBright = background,
        surfaceDim = over(0.05f),
        surfaceContainerLowest = background,
        surfaceContainerLow = over(0.03f),
        surfaceContainer = over(0.05f),
        surfaceContainerHigh = over(0.08f),
        surfaceContainerHighest = over(0.1f),
        // Material's own is too light for the stronger colors of the day
        error = if (isDark) Color(0xFFFFDAD6) else Color(0xFF5F0B0A),
        onError = background,
    )
}

/** Closer to the size of the text on the other pages */
private fun Typography.forPage() = copy(
    titleLarge = titleLarge.copy(fontSize = 26.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.015).em),
    titleMedium = titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.015).em),
    titleSmall = titleSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.W500, letterSpacing = (-0.015).em),
    bodyLarge = bodyLarge.copy(fontSize = 20.sp, letterSpacing = (-0.01).em),
    bodySmall = bodySmall.copy(fontSize = 15.sp, letterSpacing = 0.em),
)
