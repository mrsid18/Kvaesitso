package de.mm20.launcher2.themes.colors

import hct.Hct

enum class CorePaletteColor {
    Primary,
    Secondary,
    Tertiary,
    Neutral,
    NeutralVariant,
    Error,
}

data class ColorRef(
    val color: CorePaletteColor,
    val tone: Int,
)

data class CorePalette(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val neutral: Int,
    val neutralVariant: Int,
    val error: Int,
)

data class ColorScheme(
    val primary: ColorRef,
    val onPrimary: ColorRef,
    val primaryContainer: ColorRef,
    val onPrimaryContainer: ColorRef,
    val secondary: ColorRef,
    val onSecondary: ColorRef,
    val secondaryContainer: ColorRef,
    val onSecondaryContainer: ColorRef,
    val tertiary: ColorRef,
    val onTertiary: ColorRef,
    val tertiaryContainer: ColorRef,
    val onTertiaryContainer: ColorRef,
    val error: ColorRef,
    val onError: ColorRef,
    val errorContainer: ColorRef,
    val onErrorContainer: ColorRef,
    val surface: ColorRef,
    val onSurface: ColorRef,
    val onSurfaceVariant: ColorRef,
    val outline: ColorRef,
    val outlineVariant: ColorRef,
    val inverseSurface: ColorRef,
    val inverseOnSurface: ColorRef,
    val inversePrimary: ColorRef,
    val surfaceDim: ColorRef,
    val surfaceBright: ColorRef,
    val surfaceContainerLowest: ColorRef,
    val surfaceContainerLow: ColorRef,
    val surfaceContainer: ColorRef,
    val surfaceContainerHigh: ColorRef,
    val surfaceContainerHighest: ColorRef,
    val background: ColorRef,
    val onBackground: ColorRef,
    val surfaceTint: ColorRef,
    val scrim: ColorRef,
    val surfaceVariant: ColorRef,
)

fun CorePalette.get(color: CorePaletteColor): Int {
    return when (color) {
        CorePaletteColor.Primary -> primary
        CorePaletteColor.Secondary -> secondary
        CorePaletteColor.Tertiary -> tertiary
        CorePaletteColor.Neutral -> neutral
        CorePaletteColor.NeutralVariant -> neutralVariant
        CorePaletteColor.Error -> error
    }
}

fun ColorRef.get(corePalette: CorePalette): Int {
    return corePalette.get(color).atTone(tone)
}

fun Int.atTone(tone: Int): Int {
    return Hct.fromInt(this).apply {
        setTone(tone.toDouble())
    }.toInt()
}
