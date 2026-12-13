package de.mm20.launcher2.searchable

import de.mm20.launcher2.database.entities.SavedSearchableEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemovedSearchableTest {
    @Test
    fun skipsSavedItemsFromRemovedProviders() = runBlocking {
        val requestedTypes = mutableListOf<String>()
        val types = listOf("nextcloud", "owncloud", "osm", "plugin.location", "wikipedia", "file")
        for (type in types) {
            val item = SavedSearchableEntity(
                key = "$type://old",
                type = type,
                serializedSearchable = "{}",
                launchCount = 1,
                pinPosition = 1,
                visibility = 0,
                weight = 0.5,
            )
            val result = deserializeSavedSearchable(item) {
                requestedTypes.add(it)
                null
            }
            assertNull(result)
        }

        assertEquals(listOf("file"), requestedTypes)
    }
}
