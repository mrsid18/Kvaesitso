package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroEditRulesTest {
    private val a = metroAppTile("a")
    private val b = metroAppTile("b").copy(size = MetroTileSize.Wide)
    private val c = metroAppTile("c")
    private val order = listOf(a, b, c)

    @Test fun movesInBothDirectionsAndReordersWithoutDiscardingUnseenTiles() {
        assertEquals(listOf(b, c, a), order.moveTile("a", "c"))
        assertEquals(listOf(c, a, b), order.moveTile("c", "a"))
        assertSame(order, order.moveTile("a", "missing"))
        assertEquals(listOf(c, b, a), order.reorderTiles(listOf("c", "a", "missing")))
    }

    @Test fun sizesCycleWithoutChangingIdentityOrOrder() {
        val medium = order.resizeTile(a.id, a.size.nextSize())
        val wide = medium.resizeTile(a.id, medium.first().size.nextSize())
        assertEquals(listOf(a.copy(size = MetroTileSize.Medium), b, c), medium)
        assertEquals(listOf(a.copy(size = MetroTileSize.Wide), b, c), wide)
        assertEquals(order, wide.resizeTile(a.id, wide.first().size.nextSize()))
    }

    @Test fun unpinAndUndoRestoreBothEdgesAndOriginalSize() {
        val cards = listOf(b, a, c.copy(size = MetroTileSize.Medium))
        for (index in listOf(0, cards.lastIndex)) {
            val tile = cards[index]
            val unpinned = cards.unpinTile(tile.id)
            val undo = UnpinnedTile(tile, index)
            assertEquals(cards.filterIndexed { i, _ -> i != index }, unpinned)
            assertEquals(cards, undo.restore(unpinned))
            assertEquals(listOf(tile), undo.restore(emptyList()))
            assertSame(cards, undo.restore(cards))
        }
    }

    @Test fun aStationaryFingerCannotHitTheReplacementAfterReflow() {
        val first = MetroTileRect(0f, 0f, 90f, 90f)
        val second = MetroTileRect(94f, 0f, 184f, 90f)
        val third = MetroTileRect(188f, 0f, 278f, 90f)
        val drag = MetroDragOrder(order, a.id)
        assertEquals(listOf(b, a, c), drag.hover(100f, 10f, 4f, listOf("a" to first, "b" to second, "c" to third)))
        val reflow = listOf("b" to first, "c" to second, "a" to third)
        assertEquals(listOf(b, a, c), drag.hover(100f, 10f, 4f, reflow))
        assertEquals(listOf(b, a, c), drag.hover(92f, 10f, 4f, reflow))
        assertEquals(order, drag.hover(80f, 10f, 4f, reflow))
    }

    @Test fun aCancelledDragRestoresTheStartingOrderInsteadOfCommittingItsPreview() {
        val drag = MetroDragOrder(order, a.id)
        drag.hover(15f, 10f, 4f, listOf("c" to MetroTileRect(10f, 0f, 100f, 90f)))
        assertEquals(listOf(b, c, a), drag.finish(cancelled = false))
        assertSame(order, drag.finish(cancelled = true))
    }

    @Test fun batchAddAppendsOnlyNewAppKeysAndSpecialIdentities() {
        val weather = MetroTileConfig("weather", kind = MetroTileKind.Weather)
        val person = MetroTileConfig("person1", "lookup1", MetroTileKind.Person)
        val another = MetroTileConfig("person2", "lookup2", MetroTileKind.Person)
        val saved = listOf(b, weather, person)
        val picks = listOf(a, b.copy(id = "old-b"), weather.copy(id = "new-weather"), a,
            person.copy(id = "new-person"), another, c)
        assertEquals(saved + listOf(a, another, c), saved.addTiles(picks))
        assertEquals(setOf("b"), saved.pinnedAppKeys())
    }

    @Test fun aPersonTileOnlyAcceptsIndividualContactPaths() {
        assertTrue(isMetroContactItemPath(listOf("contacts", "123")))
        assertTrue(isMetroContactItemPath(listOf("contacts", "lookup", "key")))
        assertTrue(isMetroContactItemPath(listOf("contacts", "lookup", "key", "123")))
        assertFalse(isMetroContactItemPath(listOf("contacts")))
        assertFalse(isMetroContactItemPath(listOf("contacts", "filter", "name")))
        assertFalse(isMetroContactItemPath(listOf("contacts", "lookup", "key", "photo")))
    }
}
