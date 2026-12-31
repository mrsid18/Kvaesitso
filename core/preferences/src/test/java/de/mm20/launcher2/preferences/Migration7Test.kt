@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.migrations.Migration7
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration7Test {
    private fun migrate(json: String): LauncherSettingsData = runBlocking {
        Migration7().migrate(decodeLauncherSettings(json.byteInputStream()))
    }

    @Test
    fun minimalHomeGetsPeopleOnSwipeRight() {
        val settings = migrate("""{"schemaVersion": 6, "homeScreenMinimal": true, "gesturesSwipeRight": {"type": "no_action"}}""")
        assertEquals(7, settings.schemaVersion)
        assertEquals(GestureAction.People, settings.gesturesSwipeRight)
    }

    @Test
    fun otherHomeScreensKeepTheirGesture() {
        val settings = migrate("""{"schemaVersion": 6, "homeScreenMinimal": false, "gesturesSwipeRight": {"type": "feed"}}""")
        assertEquals(7, settings.schemaVersion)
        assertEquals(GestureAction.Feed, settings.gesturesSwipeRight)
    }

    @Test
    fun migrationOnlyRunsOnce() = runBlocking {
        assertTrue(Migration7().shouldMigrate(LauncherSettingsData(schemaVersion = 6)))
        assertFalse(Migration7().shouldMigrate(LauncherSettingsData()))
    }
}
