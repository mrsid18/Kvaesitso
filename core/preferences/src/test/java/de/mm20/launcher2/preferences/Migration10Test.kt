@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.migrations.Migration10
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration10Test {
    private fun migrate(json: String) = runBlocking {
        Migration10().migrate(decodeLauncherSettings(json.byteInputStream()))
    }

    @Test
    fun classicHomeMovesToMinimal() {
        val settings = migrate(
            """{"schemaVersion": 9, "homeScreenMinimal": false, "homeScreenWidgets": true, "clockWidgetStyle2": "Orbit",
                "searchBarStyle": "Solid", "gesturesSwipeLeft": {"type": "no_action"}, "gesturesSwipeUp": {"type": "recents"}}"""
        )
        assertEquals(10, settings.schemaVersion)
        assertTrue(settings.homeScreenMinimal)
        assertEquals(GestureAction.Plans, settings.gesturesSwipeLeft)
        assertEquals(GestureAction.People, settings.gesturesSwipeRight)
        assertEquals(GestureAction.Recents, settings.gesturesSwipeUp)
    }

    @Test
    fun minimalKeepsItsGestures() {
        val settings = migrate("""{"schemaVersion": 9, "homeScreenMinimal": true, "gesturesSwipeLeft": {"type": "feed"}}""")
        assertEquals(10, settings.schemaVersion)
        assertEquals(GestureAction.Feed, settings.gesturesSwipeLeft)
    }

    @Test
    fun migrationOnlyRunsOnce() = runBlocking {
        assertTrue(Migration10().shouldMigrate(LauncherSettingsData(schemaVersion = 9)))
        assertFalse(Migration10().shouldMigrate(LauncherSettingsData()))
    }
}
