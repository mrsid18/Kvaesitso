package de.mm20.launcher2.searchable

import de.mm20.launcher2.database.entities.SavedSearchableEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class AppRankingTest {
    private fun item(key: String, launches: Int, weight: Double, pin: Int = 0, visibility: Int = 0, type: String = "app") =
        SavedSearchableEntity(key, type, "{}", launches, pin, visibility, weight)

    @Test
    fun keepsPinsAndVisibilityAndTakesTheHigherUsage() {
        val current = listOf(item("a", 5, 0.4, pin = 3), item("b", 50, 0.1, visibility = 2))
        val backup = listOf(item("a", 100, 0.2, pin = 1), item("b", 10, 0.3))
        val merged = mergeAppRanking(current, backup)
        assertEquals(listOf(item("a", 100, 0.4, pin = 3), item("b", 50, 0.3, visibility = 2)), merged)
        assertEquals(merged, mergeAppRanking(merged, backup))
    }

    @Test
    fun addsNewAppsUnpinnedAndSkipsHiddenAndOtherItems() {
        val backup = listOf(
            item("new", 7, 0.2, pin = 4),
            item("hidden", 90, 0.5, visibility = 2),
            item("person", 9, 0.1, type = "contact"),
        )
        assertEquals(listOf(item("new", 7, 0.2)), mergeAppRanking(emptyList(), backup))
    }
}
