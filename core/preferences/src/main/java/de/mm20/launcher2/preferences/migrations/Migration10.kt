@file:Suppress("DEPRECATION")

package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.LauncherSettingsData

/** The classic home is gone. Who used it moves to Minimal, with its pages on swipe left and right. */
@Suppress("DEPRECATION")
class Migration10 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 10
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        if (currentData.homeScreenMinimal) return currentData.copy(schemaVersion = 10)
        return currentData.copy(
            schemaVersion = 10,
            homeScreenMinimal = true,
            gesturesSwipeLeft = GestureAction.Plans,
            gesturesSwipeRight = GestureAction.People,
        )
    }
}
