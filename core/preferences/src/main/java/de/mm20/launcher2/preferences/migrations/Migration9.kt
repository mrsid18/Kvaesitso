package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.preferences.MinimalColors
import de.mm20.launcher2.preferences.MinimalTheme

/** Splits the theme of the minimal home into a background and its colors. It looks the same as before. */
class Migration9 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 9
    }

    @Suppress("DEPRECATION")
    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        val theme = currentData.homeScreenMinimalTheme
        return currentData.copy(
            schemaVersion = 9,
            homeScreenMinimalBackground = when (theme) {
                MinimalTheme.Daylight, MinimalTheme.Black -> MinimalBackground.Plain
                MinimalTheme.Horizon -> MinimalBackground.Horizon
                MinimalTheme.Sun, MinimalTheme.SunDark -> MinimalBackground.Sun
                MinimalTheme.Bands -> MinimalBackground.Bands
                MinimalTheme.Bloom, MinimalTheme.BloomDark -> MinimalBackground.Bloom
                MinimalTheme.Dunes -> MinimalBackground.Dunes
            },
            homeScreenMinimalColors = when (theme) {
                MinimalTheme.Black -> MinimalColors.Black
                MinimalTheme.SunDark, MinimalTheme.BloomDark -> MinimalColors.Dark
                else -> MinimalColors.Light
            },
        )
    }
}
