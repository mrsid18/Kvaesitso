@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.preferences.PendingWidget
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.gestures
import de.mm20.launcher2.preferences.ui.GestureSettingsData

/**
 * The People and Plans pages are gone. Their gestures move to the widgets page, and the widgets that
 * took their place are noted down for the launcher to add.
 */
class Migration12 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 12
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        val inUse = currentData.gestures
        val others = currentData.homeScreenLayoutGestures
        // The entry of the layout in use is left over from the last switch, and out of date
        val actions = (others.filterKeys { it != currentData.homeScreenLayout }.values + inUse)
            .flatMap { it.actions() }
        val pending = buildSet {
            if (GestureAction.Plans in actions) {
                add(PendingWidget.Calendar)
                add(PendingWidget.DailyNote)
            }
            if (GestureAction.People in actions) add(PendingWidget.People)
        }
        val gestures = inUse.withoutPages()
        return currentData.copy(
            schemaVersion = 12,
            gesturesSwipeDown = gestures.swipeDown,
            gesturesSwipeLeft = gestures.swipeLeft,
            gesturesSwipeRight = gestures.swipeRight,
            gesturesSwipeUp = gestures.swipeUp,
            gesturesDoubleTap = gestures.doubleTap,
            gesturesLongPress = gestures.longPress,
            gesturesHomeButton = gestures.homeButton,
            homeScreenLayoutGestures = others.mapValues { it.value.withoutPages() },
            pendingWidgets = currentData.pendingWidgets + pending,
        )
    }
}

private fun GestureSettingsData.actions() =
    listOf(swipeDown, swipeLeft, swipeRight, swipeUp, doubleTap, longPress, homeButton)

/**
 * The first Plans gesture, or without one the first People gesture, opens the widgets page, unless a
 * gesture already does. The other gestures of the two pages do nothing.
 */
private fun GestureSettingsData.withoutPages(): GestureSettingsData {
    val actions = actions().toMutableList()
    val widgets = GestureAction.Widgets(WidgetScreenTarget.Widgets1)
    // Plans goes first, so that it wins over People
    for (page in listOf(GestureAction.Plans, GestureAction.People)) {
        for (i in actions.indices) {
            if (actions[i] == page) actions[i] = if (widgets in actions) GestureAction.NoAction else widgets
        }
    }
    val (swipeDown, swipeLeft, swipeRight, swipeUp, doubleTap) = actions
    return GestureSettingsData(swipeDown, swipeLeft, swipeRight, swipeUp, doubleTap, actions[5], actions[6])
}
