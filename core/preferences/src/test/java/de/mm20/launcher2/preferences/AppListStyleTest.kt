package de.mm20.launcher2.preferences

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class AppListStyleTest {
    @Test
    fun defaultsToMinimal() {
        assertEquals(AppListStyle.Minimal, LauncherSettingsData().appListStyle)
    }

    @Test
    fun oldGridListSettingGivesMinimal() {
        val settings = decodeLauncherSettings("""{"gridList": true}""".byteInputStream())

        assertEquals(AppListStyle.Minimal, settings.appListStyle)
    }

    @Test
    fun survivesRoundTrip() {
        for (style in AppListStyle.entries) {
            val json = Json.encodeToString(
                LauncherSettingsData.serializer(),
                LauncherSettingsData(appListStyle = style),
            )

            assertEquals(style, decodeLauncherSettings(json.byteInputStream()).appListStyle)
        }
    }
}
