package de.mm20.launcher2.semantic

import org.junit.Assert.assertEquals
import org.junit.Test

class ChangesTest {
    private val listed = listOf(
        SemanticEntry("same", "Same", "1"),
        SemanticEntry("edited", "Edited", "2"),
        SemanticEntry("new", "New", "1"),
    )
    private val stored = mapOf("same" to "1", "edited" to "1", "gone" to "1")

    @Test
    fun readsWhatIsNewOrChangedAndRemovesWhatIsGone() {
        val changes = changes(listed, stored, stale = false)

        assertEquals(setOf("gone"), changes.removed)
        assertEquals(listOf("edited", "new"), changes.changed.map { it.id })
    }

    @Test
    fun readsEverythingAfterTheModelChanged() {
        val changes = changes(listed + listed, stored, stale = true)

        assertEquals(setOf("gone"), changes.removed)
        assertEquals(listOf("same", "edited", "new"), changes.changed.map { it.id })
    }

    @Test
    fun anEmptyListRemovesEverything() {
        assertEquals(stored.keys, changes(emptyList(), stored, stale = false).removed)
    }
}
