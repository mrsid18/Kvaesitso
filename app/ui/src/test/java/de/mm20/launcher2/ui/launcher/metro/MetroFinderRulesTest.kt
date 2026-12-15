package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Test

class MetroFinderRulesTest {
    private val labels = listOf("Calendar", "Camera", "Google Maps", "Maps.me", "1Password")
    private val starts = labels.map(::metroFinderStarts)

    @Test
    fun everyWordIsAStart() {
        assertEquals(listOf("googlemaps", "maps"), metroFinderStarts("Google Maps"))
        assertEquals(listOf("mapsme", "me"), metroFinderStarts("Maps.me"))
        assertEquals(listOf("password"), metroFinderStarts("1Password"))
    }

    @Test
    fun nothingTypedFindsAll() {
        val found = metroFind(starts, "")
        assertEquals(labels.indices.toList(), found.hits)
        assertEquals(setOf('c', 'g', 'm', 'p'), found.next)
    }

    @Test
    fun lettersNarrowDownAndOnlyLetterThatFindSomethingCanFollow() {
        val ca = metroFind(starts, "ca")
        assertEquals(listOf(0, 1), ca.hits)
        assertEquals(setOf('l', 'm'), ca.next)

        val map = metroFind(starts, "map")
        assertEquals(listOf(2, 3), map.hits)
        assertEquals(setOf('s'), map.next)
    }

    @Test
    fun longListsSpreadOverTheSky() {
        assertEquals(3, metroFinderStep(0, 4))
        assertEquals(7, metroFinderStep(6, 7))
        assertEquals(0, metroFinderStep(0, 40))
        assertEquals(7, metroFinderStep(39, 40))
    }
}
