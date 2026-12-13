package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.migrations.Migration9
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration9Test {
    private fun migrate(theme: String) = runBlocking {
        val json = """{"schemaVersion": 8, "homeScreenMinimalTheme": "$theme"}"""
        val settings = Migration9().migrate(decodeLauncherSettings(json.byteInputStream()))
        assertEquals(9, settings.schemaVersion)
        settings.homeScreenMinimalBackground to settings.homeScreenMinimalColors
    }

    @Test
    fun everyThemeKeepsItsLook() {
        assertEquals(MinimalBackground.Plain to MinimalColors.Light, migrate("Daylight"))
        assertEquals(MinimalBackground.Horizon to MinimalColors.Light, migrate("Horizon"))
        assertEquals(MinimalBackground.Sun to MinimalColors.Light, migrate("Sun"))
        assertEquals(MinimalBackground.Sun to MinimalColors.Dark, migrate("SunDark"))
        assertEquals(MinimalBackground.Bands to MinimalColors.Light, migrate("Bands"))
        assertEquals(MinimalBackground.Bloom to MinimalColors.Light, migrate("Bloom"))
        assertEquals(MinimalBackground.Bloom to MinimalColors.Dark, migrate("BloomDark"))
        assertEquals(MinimalBackground.Dunes to MinimalColors.Light, migrate("Dunes"))
        assertEquals(MinimalBackground.Plain to MinimalColors.Black, migrate("BlackWhite"))
    }

    @Test
    fun migrationOnlyRunsOnce() = runBlocking {
        assertTrue(Migration9().shouldMigrate(LauncherSettingsData(schemaVersion = 8)))
        assertFalse(Migration9().shouldMigrate(LauncherSettingsData()))
    }
}
