package de.mm20.launcher2.ui.theme.colorscheme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.themes.colors.CorePalette
import de.mm20.launcher2.themes.colors.DefaultDarkColorScheme
import de.mm20.launcher2.themes.colors.DefaultLightColorScheme
import de.mm20.launcher2.themes.colors.get
import de.mm20.launcher2.ui.locals.LocalWallpaperColors
import dynamiccolor.ColorSpec
import hct.Hct
import org.koin.compose.koinInject
import scheme.SchemeExpressive
import scheme.SchemeTonalSpot

@Composable
fun colorSchemeOf(dark: Boolean): ColorScheme {
    val colorScheme = if (dark) DefaultDarkColorScheme else DefaultLightColorScheme
    val corePalette = systemCorePalette(dark)
    return remember(colorScheme, corePalette) {
        ColorScheme(
            primary = Color(colorScheme.primary.get(corePalette)),
            onPrimary = Color(colorScheme.onPrimary.get(corePalette)),
            primaryContainer = Color(colorScheme.primaryContainer.get(corePalette)),
            onPrimaryContainer = Color(colorScheme.onPrimaryContainer.get(corePalette)),
            secondary = Color(colorScheme.secondary.get(corePalette)),
            onSecondary = Color(colorScheme.onSecondary.get(corePalette)),
            secondaryContainer = Color(colorScheme.secondaryContainer.get(corePalette)),
            onSecondaryContainer = Color(colorScheme.onSecondaryContainer.get(corePalette)),
            tertiary = Color(colorScheme.tertiary.get(corePalette)),
            onTertiary = Color(colorScheme.onTertiary.get(corePalette)),
            tertiaryContainer = Color(colorScheme.tertiaryContainer.get(corePalette)),
            onTertiaryContainer = Color(colorScheme.onTertiaryContainer.get(corePalette)),
            error = Color(colorScheme.error.get(corePalette)),
            onError = Color(colorScheme.onError.get(corePalette)),
            errorContainer = Color(colorScheme.errorContainer.get(corePalette)),
            onErrorContainer = Color(colorScheme.onErrorContainer.get(corePalette)),
            surface = Color(colorScheme.surface.get(corePalette)),
            onSurface = Color(colorScheme.onSurface.get(corePalette)),
            onSurfaceVariant = Color(colorScheme.onSurfaceVariant.get(corePalette)),
            outline = Color(colorScheme.outline.get(corePalette)),
            outlineVariant = Color(colorScheme.outlineVariant.get(corePalette)),
            surfaceContainerLowest = Color(colorScheme.surfaceContainerLowest.get(corePalette)),
            surfaceContainerLow = Color(colorScheme.surfaceContainerLow.get(corePalette)),
            surfaceContainer = Color(colorScheme.surfaceContainer.get(corePalette)),
            surfaceContainerHigh = Color(colorScheme.surfaceContainerHigh.get(corePalette)),
            surfaceContainerHighest = Color(colorScheme.surfaceContainerHighest.get(corePalette)),
            surfaceDim = Color(colorScheme.surfaceDim.get(corePalette)),
            surfaceBright = Color(colorScheme.surfaceBright.get(corePalette)),
            inverseOnSurface = Color(colorScheme.inverseOnSurface.get(corePalette)),
            inverseSurface = Color(colorScheme.inverseSurface.get(corePalette)),
            inversePrimary = Color(colorScheme.inversePrimary.get(corePalette)),
            surfaceTint = Color(colorScheme.surfaceTint.get(corePalette)),
            background = Color(colorScheme.background.get(corePalette)),
            onBackground = Color(colorScheme.onBackground.get(corePalette)),
            scrim = Color(colorScheme.scrim.get(corePalette)),
            surfaceVariant = Color(colorScheme.surfaceVariant.get(corePalette)),
        )
    }
}

@Composable
private fun systemCorePalette(dark: Boolean): CorePalette {
    val uiSettings: UiSettings = koinInject()
    val compatModeColors by remember {
        uiSettings.compatModeColors
    }.collectAsState(false)

    if (Build.VERSION.SDK_INT >= 31 && !compatModeColors) {
        val context = LocalContext.current
        return CorePalette(
            primary = ContextCompat.getColor(context, android.R.color.system_accent1_500),
            secondary = ContextCompat.getColor(context, android.R.color.system_accent2_500),
            tertiary = ContextCompat.getColor(context, android.R.color.system_accent3_500),
            neutral = ContextCompat.getColor(context, android.R.color.system_neutral1_500),
            neutralVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_500),
            error = 0xFFB3261E.toInt(),
        )
    }
    val wallpaperColors = LocalWallpaperColors.current
    return remember(wallpaperColors) {
        val corePalette = SchemeTonalSpot(
            Hct.fromInt(
                wallpaperColors.primary.toArgb()),
            dark,
            0.0,
            ColorSpec.SpecVersion.SPEC_2026,
        )
        CorePalette(
            primary = corePalette.primaryPaletteKeyColor,
            secondary = corePalette.secondaryPaletteKeyColor,
            tertiary = corePalette.tertiaryPaletteKeyColor,
            neutral = corePalette.neutralPaletteKeyColor,
            neutralVariant = corePalette.neutralVariantPaletteKeyColor,
            error = corePalette.errorPalette.keyColor.toInt(),
        )
    }
}
