@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.LauncherSettingsData

/** Minimal home gets the page with the week and notes on swipe left. Other layouts keep what they had. */
class Migration8 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 8
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 8,
            gesturesSwipeLeft = if (currentData.homeScreenMinimal) {
                GestureAction.Plans
            } else {
                currentData.gesturesSwipeLeft
            },
        )
    }
}
