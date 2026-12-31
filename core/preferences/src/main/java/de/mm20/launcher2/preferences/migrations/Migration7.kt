@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.LauncherSettingsData

/** Minimal home gets the People page on swipe right. Other layouts keep what they had. */
class Migration7 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 7
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 7,
            gesturesSwipeRight = if (currentData.homeScreenMinimal) {
                GestureAction.People
            } else {
                currentData.gesturesSwipeRight
            },
        )
    }
}
