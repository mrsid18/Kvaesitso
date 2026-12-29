package de.mm20.launcher2.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.theme.colorscheme.colorSchemeOf
import de.mm20.launcher2.ui.theme.shapes.LauncherShapes
import de.mm20.launcher2.ui.theme.typography.LauncherTypography
import org.koin.compose.koinInject
import de.mm20.launcher2.preferences.ColorScheme as ColorSchemePref


@Composable
fun LauncherTheme(
    content: @Composable () -> Unit
) {
    val uiSettings: UiSettings = koinInject()

    val colorSchemePref by remember { uiSettings.colorScheme }.collectAsState(null)
    // Otherwise it would flash in the system's theme first
    if (colorSchemePref == null) return

    val darkTheme =
        colorSchemePref == ColorSchemePref.Dark || colorSchemePref == ColorSchemePref.System && isSystemInDarkTheme()

    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorSchemeOf(darkTheme),
            typography = LauncherTypography,
            shapes = LauncherShapes,
            content = content
        )
    }
}

