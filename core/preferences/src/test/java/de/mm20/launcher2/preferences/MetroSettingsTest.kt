package de.mm20.launcher2.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroSettingsTest {
    @Test fun roundTripsTheStoredOrderAndAnExplicitlyEmptyLayout() {
        val settings = LauncherSettingsData(
            homeScreenMetro = false,
            metroTiles = listOf(
                MetroTileConfig("clock", "app://clock:Main", MetroTileKind.App, MetroTileSize.Small),
                MetroTileConfig("weather", kind = MetroTileKind.Weather, size = MetroTileSize.Medium),
                MetroTileConfig("calendar", "app://calendar:Main", MetroTileKind.App, MetroTileSize.Wide),
                MetroTileConfig("alarm", kind = MetroTileKind.NextAlarm, size = MetroTileSize.Medium),
                MetroTileConfig("battery", kind = MetroTileKind.Battery),
                MetroTileConfig("storage", kind = MetroTileKind.Storage, size = MetroTileSize.Wide),
                MetroTileConfig("person", "content://com.android.contacts/contacts/lookup/123", MetroTileKind.Person),
            ),
        )
        for (value in listOf(settings, settings.copy(metroTiles = emptyList()))) {
            assertEquals(value, launcherSettingsJson.decodeFromString<LauncherSettingsData>(launcherSettingsJson.encodeToString(value)))
        }
    }

    @Test fun oldSettingsAreEnabledButNotInitialized() {
        val settings = launcherSettingsJson.decodeFromString<LauncherSettingsData>("""{"gridColumnCount": 7}""")
        assertEquals(7, settings.gridColumnCount)
        assertTrue(settings.homeScreenMetro)
        assertNull(settings.metroTiles)
    }

    @Test fun futureEnumsAndFieldsDoNotDiscardOtherSettingsOrTiles() {
        val settings = launcherSettingsJson.decodeFromString<LauncherSettingsData>(
            """{
                "homeScreenMetro": false,
                "gridColumnCount": 6,
                "newLauncherSetting": true,
                "metroTiles": [
                    {"id":"future", "kind":"Music", "size":"Tall", "newTileSetting":1},
                    {"id":"app", "key":"app://clock:Main", "kind":"App"},
                    {"id":"partial"}
                ]
            }""",
        )
        assertFalse(settings.homeScreenMetro)
        assertEquals(6, settings.gridColumnCount)
        assertEquals(listOf("future", "app", "partial"), settings.metroTiles?.map { it.id })
        assertEquals(listOf(MetroTileKind.Unknown, MetroTileKind.App, MetroTileKind.Unknown), settings.metroTiles?.map { it.kind })
        assertEquals(listOf(MetroTileSize.Small, MetroTileSize.Small, MetroTileSize.Small), settings.metroTiles?.map { it.size })
    }
}
