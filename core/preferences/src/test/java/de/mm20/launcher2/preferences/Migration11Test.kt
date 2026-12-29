package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.migrations.Migration11
import de.mm20.launcher2.search.SearchFilters
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration11Test {
    private fun migrate(data: LauncherSettingsData) = runBlocking { Migration11().migrate(data) }

    @Test
    fun whatTheFilterLeftOutIsSwitchedOff() {
        val settings = migrate(
            LauncherSettingsData(
                schemaVersion = 10,
                contactSearchProviders = setOf("local", "plugin"),
                searchFilter = SearchFilters(allowNetwork = true, contacts = false, tools = false),
            )
        )
        assertEquals(11, settings.schemaVersion)
        assertEquals(emptySet<String>(), settings.contactSearchProviders)
        assertFalse(settings.calculatorEnabled)
        assertFalse(settings.unitConverterEnabled)
        assertEquals(setOf("local"), settings.fileSearchProviders)
        assertEquals(SearchFilters(allowNetwork = true), settings.searchFilter)
    }

    @Test
    fun whatWasOffStaysOff() {
        val settings = migrate(LauncherSettingsData(schemaVersion = 10, shortcutSearchEnabled = false))
        assertFalse(settings.shortcutSearchEnabled)
        assertTrue(settings.websiteSearchEnabled)
        assertEquals(setOf("local"), settings.contactSearchProviders)
    }

    @Test
    fun migrationOnlyRunsOnce() = runBlocking {
        assertTrue(Migration11().shouldMigrate(LauncherSettingsData(schemaVersion = 10)))
        assertFalse(Migration11().shouldMigrate(LauncherSettingsData()))
    }
}
