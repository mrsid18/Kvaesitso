package de.mm20.launcher2.ui.theme.typography

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.themes.typography.DefaultEmphasizedTextStyles
import de.mm20.launcher2.themes.typography.DefaultTextStyles
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex
import de.mm20.launcher2.themes.typography.FontWeight as ThemeFontWeight
import de.mm20.launcher2.themes.typography.TextStyle as ThemeTextStyle

private val font = GoogleSansFlex(emptyMap())

val LauncherTypography = Typography().let { base ->
    base.copy(
        displayLarge = textStyleOf(DefaultTextStyles.displayLarge!!, base.displayLarge),
        displayLargeEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.displayLarge!!,
            DefaultTextStyles.displayLarge!!,
            base.displayLargeEmphasized,
        ),
        displayMedium = textStyleOf(DefaultTextStyles.displayMedium!!, base.displayMedium),
        displayMediumEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.displayMedium!!,
            DefaultTextStyles.displayMedium!!,
            base.displayMediumEmphasized,
        ),
        displaySmall = textStyleOf(DefaultTextStyles.displaySmall!!, base.displaySmall),
        displaySmallEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.displaySmall!!,
            DefaultTextStyles.displaySmall!!,
            base.displaySmallEmphasized,
        ),
        headlineLarge = textStyleOf(DefaultTextStyles.headlineLarge!!, base.headlineLarge),
        headlineLargeEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.headlineLarge!!,
            DefaultTextStyles.headlineLarge!!,
            base.headlineLargeEmphasized,
        ),
        headlineMedium = textStyleOf(DefaultTextStyles.headlineMedium!!, base.headlineMedium),
        headlineMediumEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.headlineMedium!!,
            DefaultTextStyles.headlineMedium!!,
            base.headlineMediumEmphasized,
        ),
        headlineSmall = textStyleOf(DefaultTextStyles.headlineSmall!!, base.headlineSmall),
        headlineSmallEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.headlineSmall!!,
            DefaultTextStyles.headlineSmall!!,
            base.headlineSmallEmphasized,
        ),
        titleLarge = textStyleOf(DefaultTextStyles.titleLarge!!, base.titleLarge),
        titleLargeEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.titleLarge!!,
            DefaultTextStyles.titleLarge!!,
            base.titleLargeEmphasized,
        ),
        titleMedium = textStyleOf(DefaultTextStyles.titleMedium!!, base.titleMedium),
        titleMediumEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.titleMedium!!,
            DefaultTextStyles.titleMedium!!,
            base.titleMediumEmphasized,
        ),
        titleSmall = textStyleOf(DefaultTextStyles.titleSmall!!, base.titleSmall),
        titleSmallEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.titleSmall!!,
            DefaultTextStyles.titleSmall!!,
            base.titleSmallEmphasized,
        ),
        bodyLarge = textStyleOf(DefaultTextStyles.bodyLarge!!, base.bodyLarge),
        bodyLargeEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.bodyLarge!!,
            DefaultTextStyles.bodyLarge!!,
            base.bodyLargeEmphasized,
        ),
        bodyMedium = textStyleOf(DefaultTextStyles.bodyMedium!!, base.bodyMedium),
        bodyMediumEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.bodyMedium!!,
            DefaultTextStyles.bodyMedium!!,
            base.bodyMediumEmphasized,
        ),
        bodySmall = textStyleOf(DefaultTextStyles.bodySmall!!, base.bodySmall),
        bodySmallEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.bodySmall!!,
            DefaultTextStyles.bodySmall!!,
            base.bodySmallEmphasized,
        ),
        labelLarge = textStyleOf(DefaultTextStyles.labelLarge!!, base.labelLarge),
        labelLargeEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.labelLarge!!,
            DefaultTextStyles.labelLarge!!,
            base.labelLargeEmphasized,
        ),
        labelMedium = textStyleOf(DefaultTextStyles.labelMedium!!, base.labelMedium),
        labelMediumEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.labelMedium!!,
            DefaultTextStyles.labelMedium!!,
            base.labelMediumEmphasized,
        ),
        labelSmall = textStyleOf(DefaultTextStyles.labelSmall!!, base.labelSmall),
        labelSmallEmphasized = emphasizedTextStyleOf(
            DefaultEmphasizedTextStyles.labelSmall!!,
            DefaultTextStyles.labelSmall!!,
            base.labelSmallEmphasized,
        ),
    )
}

private fun textStyleOf(
    style: ThemeTextStyle<ThemeFontWeight.Absolute?>,
    base: TextStyle,
): TextStyle {
    return base.copy(
        fontFamily = font,
        fontWeight = style.fontWeight?.weight?.let { FontWeight(it.coerceIn(100, 900)) }
            ?: base.fontWeight,
        fontSize = style.fontSize?.sp ?: base.fontSize,
        lineHeight = style.lineHeight?.em ?: base.lineHeight,
        letterSpacing = style.letterSpacing?.em ?: base.letterSpacing,
    )
}

/**
 * [style] only overrides what differs from [parent].
 */
private fun emphasizedTextStyleOf(
    style: ThemeTextStyle<ThemeFontWeight?>,
    parent: ThemeTextStyle<ThemeFontWeight.Absolute?>,
    base: TextStyle,
): TextStyle {
    val weight = style.fontWeight
    val parentWeight = parent.fontWeight

    val fontWeight = when (weight) {
        is ThemeFontWeight.Absolute -> FontWeight(weight.weight.coerceIn(100, 900))
        is ThemeFontWeight.Relative if (parentWeight != null) -> {
            FontWeight((parentWeight.weight + weight.relativeWeight).coerceIn(100, 900))
        }

        else -> base.fontWeight
    }

    return base.copy(
        fontFamily = font,
        fontWeight = fontWeight,
        fontSize = (style.fontSize ?: parent.fontSize)?.sp ?: base.fontSize,
        lineHeight = (style.lineHeight ?: parent.lineHeight)?.em ?: base.lineHeight,
        letterSpacing = (style.letterSpacing ?: parent.letterSpacing)?.em ?: base.letterSpacing,
    )
}
