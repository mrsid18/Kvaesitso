@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.migrations.Migration8
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration8Test {
    private fun migrate(json: String): LauncherSettingsData = runBlocking {
        Migration8().migrate(decodeLauncherSettings(json.byteInputStream()))
    }

    @Test
    fun minimalHomeGetsPlansOnSwipeLeft() {
        val settings = migrate("""{"schemaVersion": 7, "homeScreenMinimal": true, "gesturesSwipeLeft": {"type": "no_action"}}""")
        assertEquals(8, settings.schemaVersion)
        assertEquals(GestureAction.Plans, settings.gesturesSwipeLeft)
    }

    @Test
    fun otherHomeScreensKeepTheirGesture() {
        val settings = migrate("""{"schemaVersion": 7, "homeScreenMinimal": false, "gesturesSwipeLeft": {"type": "feed"}}""")
        assertEquals(8, settings.schemaVersion)
        assertEquals(GestureAction.Feed, settings.gesturesSwipeLeft)
    }

    @Test
    fun migrationOnlyRunsOnce() = runBlocking {
        assertTrue(Migration8().shouldMigrate(LauncherSettingsData(schemaVersion = 7)))
        assertFalse(Migration8().shouldMigrate(LauncherSettingsData()))
    }
}
