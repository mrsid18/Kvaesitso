package de.mm20.launcher2.preferences

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KvaesitsoExportTest {
    private val everywhere = { action: GestureAction ->
        LauncherSettingsData(
            gesturesSwipeDown = action,
            gesturesSwipeLeft = action,
            gesturesSwipeRight = action,
            gesturesSwipeUp = action,
            gesturesDoubleTap = action,
            gesturesLongPress = action,
            gesturesHomeButton = action,
        )
    }

    @Test
    fun noGestureIsUnknownToKvaesitso() {
        for (action in listOf(GestureAction.People, GestureAction.Plans, GestureAction.AllApps)) {
            val type = Json.encodeToString(GestureAction.serializer(), action)
            val json = Json.encodeToString(LauncherSettingsData.serializer(), everywhere(action).forKvaesitso())
            assertFalse(type, type in json)
        }
    }

    @Test
    fun sharedGesturesAndSettingsStay() {
        val settings = everywhere(GestureAction.Launch("app://a")).copy(gridColumnCount = 7)
        assertEquals(settings.copy(schemaVersion = 6), settings.forKvaesitso())
    }

    @Test
    fun kvaesitsoStillShowsAList() {
        for (style in AppListStyle.entries) {
            val json = LauncherSettingsData(appListStyle = style).toKvaesitsoJson()
            assertEquals(JsonPrimitive(style != AppListStyle.Grid), json["gridList"])
        }
    }
}
