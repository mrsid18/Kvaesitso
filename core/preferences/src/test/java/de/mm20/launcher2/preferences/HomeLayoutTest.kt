package de.mm20.launcher2.preferences

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HomeLayoutTest {
    private val minimal = LauncherSettingsData(gesturesSwipeLeft = GestureAction.Recents, gridColumnCount = 7)

    @Test
    fun aNewLayoutStartsWithItsOwnGestures() {
        val metro = minimal.withLayout(HomeLayout.Metro)
        assertEquals(HomeLayout.Metro, metro.homeScreenLayout)
        assertEquals(GestureAction.AllApps, minimal.gesturesSwipeUp)
        assertEquals(LauncherSettingsData().gestures, metro.gestures)
        assertEquals(7, metro.gridColumnCount)
    }

    @Test
    fun eachLayoutKeepsItsGestures() {
        val original = minimal.copy(gesturesSwipeUp = GestureAction.Widgets())
        val metro = original.withLayout(HomeLayout.Metro).copy(gesturesDoubleTap = GestureAction.Notifications)
        val back = metro.withLayout(HomeLayout.Minimal)
        assertEquals(original.gestures, back.gestures)
        assertEquals(metro.gestures, back.withLayout(HomeLayout.Metro).gestures)
    }

    @Test
    fun pickingTheSameLayoutChangesNothing() {
        assertSame(minimal, minimal.withLayout(HomeLayout.Minimal))
    }

    @Test
    fun storedGesturesSurviveSaving() {
        val settings = minimal.withLayout(HomeLayout.Metro)
        val json = Json.encodeToString(LauncherSettingsData.serializer(), settings)
        assertEquals(settings, decodeLauncherSettings(json.byteInputStream()))
    }
}
