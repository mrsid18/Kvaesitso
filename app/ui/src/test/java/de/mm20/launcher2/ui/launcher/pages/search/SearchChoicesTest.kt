package de.mm20.launcher2.ui.launcher.pages.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchChoicesTest {
    private fun chosen(vararg keys: String) =
        keys.foldIndexed(Choices.None) { i, choices, key -> choices.choose(key, i.toLong()) }

    @Test
    fun nothingIsLearnedAtFirst() {
        assertNull(Choices.None.learned)
        assertNull(Choices.decode(null).learned)
    }

    @Test
    fun oneChoiceIsEnough() = assertEquals("maps", chosen("maps").learned)

    @Test
    fun aStrayTapDoesNotUndoAHabit() {
        val choices = chosen("maps", "maps", "maps", "mail")
        assertEquals("maps", choices.learned)
        assertEquals(mapOf("maps" to 1.5f, "mail" to 1f), choices.counts)
        assertEquals("mail", choices.choose("mail", 4).learned)
    }

    @Test
    fun theLatestOfTheFirstTwoWins() = assertEquals("mail", chosen("maps", "mail").learned)

    @Test
    fun ofEqualCountsTheLatestWins() {
        assertEquals("b", Choices(0, mapOf("a" to 1f, "b" to 1f)).learned)
        assertEquals("a", Choices(0, mapOf("b" to 1f, "a" to 1f)).learned)
        // 2 halves to 1, the same as the new one
        assertEquals("mail", chosen("maps", "maps", "mail").learned)
    }

    @Test
    fun smallCountsAreForgotten() {
        assertEquals(setOf("a", "b"), chosen("a", "b", "b", "b").counts.keys)
        assertEquals(setOf("b"), chosen("a", "b", "b", "b", "b").counts.keys)
    }

    @Test
    fun encodingKeepsOrderAndKeys() {
        val choices = chosen("contact://a b\tc", "app://maps", "app://maps")
        val decoded = Choices.decode(choices.encode())
        assertEquals(2L, decoded.usedAt)
        assertEquals(choices.counts.toList(), decoded.counts.toList())
    }

    @Test
    fun theLeastRecentlyUsedQueriesAreDropped() {
        val all = mapOf("|c" to "30", "|a" to "10", "|b" to "20", "|d" to "40")
        assertEquals(listOf("|a", "|b"), leastRecent(all, 2))
        assertEquals(emptyList<String>(), leastRecent(all, 4))
    }
}
