package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.search.SearchFilters

/**
 * The default search filter is gone, because each source has a switch of its own. What the filter left
 * out is switched off there. Only whether to search online is left of it.
 */
class Migration11 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 11
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        val filter = currentData.searchFilter
        return currentData.copy(
            schemaVersion = 11,
            searchFilter = SearchFilters(allowNetwork = filter.allowNetwork),
            fileSearchProviders = if (filter.files) currentData.fileSearchProviders else emptySet(),
            contactSearchProviders = if (filter.contacts) currentData.contactSearchProviders else emptySet(),
            calendarSearchProviders = if (filter.events) currentData.calendarSearchProviders else emptySet(),
            shortcutSearchEnabled = currentData.shortcutSearchEnabled && filter.shortcuts,
            websiteSearchEnabled = currentData.websiteSearchEnabled && filter.websites,
            calculatorEnabled = currentData.calculatorEnabled && filter.tools,
            unitConverterEnabled = currentData.unitConverterEnabled && filter.tools,
        )
    }
}
