@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.migrations.Migration12
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration12Test {
    private val widgets = GestureAction.Widgets(WidgetScreenTarget.Widgets1)
    private val allPending = setOf(PendingWidget.Calendar, PendingWidget.DailyNote, PendingWidget.People)

    /** The defaults of version 11 */
    private val old = LauncherSettingsData(
        schemaVersion = 11,
        gesturesSwipeLeft = GestureAction.Plans,
        gesturesSwipeRight = GestureAction.People,
    )

    private fun migrate(data: LauncherSettingsData) = runBlocking { Migration12().migrate(data) }

    @Test
    fun theOldDefaultsBecomeTheNewOnes() {
        val settings = migrate(old)
        assertEquals(12, settings.schemaVersion)
        assertEquals(LauncherSettingsData().gestures, settings.gestures)
        assertEquals(widgets, settings.gesturesSwipeLeft)
        assertEquals(GestureAction.NoAction, settings.gesturesSwipeRight)
        assertEquals(allPending, settings.pendingWidgets)
    }

    @Test
    fun plansDoesNothingWhenAnotherGestureOpensTheWidgets() {
        val settings = migrate(old.copy(gesturesSwipeUp = widgets))
        assertEquals(GestureAction.NoAction, settings.gesturesSwipeLeft)
        assertEquals(GestureAction.NoAction, settings.gesturesSwipeRight)
        assertEquals(widgets, settings.gesturesSwipeUp)
        assertEquals(allPending, settings.pendingWidgets)
    }

    @Test
    fun peopleOpensTheWidgetsWhenNothingElseDoes() {
        val settings = migrate(old.copy(gesturesSwipeLeft = GestureAction.Recents))
        assertEquals(GestureAction.Recents, settings.gesturesSwipeLeft)
        assertEquals(widgets, settings.gesturesSwipeRight)
        assertEquals(setOf(PendingWidget.People), settings.pendingWidgets)
    }

    @Test
    fun anotherWidgetsPageDoesNotCount() {
        val other = GestureAction.Widgets(WidgetScreenTarget.Widgets2)
        val settings = migrate(old.copy(gesturesSwipeUp = other))
        assertEquals(widgets, settings.gesturesSwipeLeft)
        assertEquals(other, settings.gesturesSwipeUp)
    }

    @Test
    fun allGesturesAreMigratedAndOnlyOneOpensTheWidgets() {
        for (page in listOf(GestureAction.Plans, GestureAction.People)) {
            val gestures = migrate(
                old.copy(
                    gesturesSwipeDown = page,
                    gesturesSwipeLeft = page,
                    gesturesSwipeRight = page,
                    gesturesSwipeUp = page,
                    gesturesDoubleTap = page,
                    gesturesLongPress = page,
                    gesturesHomeButton = page,
                )
            ).gestures
            val none = GestureAction.NoAction
            assertEquals(widgets, gestures.swipeDown)
            assertEquals(
                listOf(none, none, none, none, none, none),
                gestures.run { listOf(swipeLeft, swipeRight, swipeUp, doubleTap, longPress, homeButton) },
            )
        }
    }

    @Test
    fun bothLayoutsAreMigrated() {
        val metro = old.gestures.copy(
            swipeLeft = GestureAction.Feed,
            swipeRight = GestureAction.NoAction,
            doubleTap = GestureAction.Plans,
        )
        val settings = migrate(
            old.copy(
                gesturesSwipeLeft = GestureAction.Recents,
                homeScreenLayoutGestures = mapOf(HomeLayout.Metro to metro),
            )
        )
        assertEquals(widgets, settings.gesturesSwipeRight)
        assertEquals(metro.copy(doubleTap = widgets), settings.homeScreenLayoutGestures[HomeLayout.Metro])
        assertEquals(allPending, settings.pendingWidgets)
    }

    @Test
    fun whatTheLayoutInUseHadBeforeTheLastSwitchDoesNotCount() {
        val settings = migrate(
            old.copy(
                gesturesSwipeLeft = GestureAction.Recents,
                gesturesSwipeRight = GestureAction.Feed,
                homeScreenLayoutGestures = mapOf(HomeLayout.Minimal to old.gestures),
            )
        )
        assertEquals(emptySet<PendingWidget>(), settings.pendingWidgets)
    }

    @Test
    fun customisedGesturesStayAndNothingIsPending() {
        val custom = old.copy(
            gesturesSwipeLeft = GestureAction.Feed,
            gesturesSwipeRight = GestureAction.Launch("app://a"),
        )
        val settings = migrate(custom)
        assertEquals(custom.copy(schemaVersion = 12), settings)
    }

    @Test
    fun migrationOnlyRunsOnce() = runBlocking {
        assertTrue(Migration12().shouldMigrate(old))
        assertFalse(Migration12().shouldMigrate(migrate(old)))
        assertFalse(Migration12().shouldMigrate(LauncherSettingsData()))
    }

    @Test
    fun oldSettingsCanStillBeRead() {
        val json = """{"schemaVersion": 11, "gesturesSwipeLeft": {"type": "plans"}, "gesturesSwipeRight": {"type": "people"}}"""
        val settings = decodeLauncherSettings(json.byteInputStream())
        assertEquals(GestureAction.Plans, settings.gesturesSwipeLeft)
        assertEquals(GestureAction.People, settings.gesturesSwipeRight)
    }

    @Test
    fun pendingWidgetsSurviveSaving() {
        val settings = migrate(old)
        val json = Json.encodeToString(LauncherSettingsData.serializer(), settings)
        assertEquals(settings, decodeLauncherSettings(json.byteInputStream()))
    }
}
