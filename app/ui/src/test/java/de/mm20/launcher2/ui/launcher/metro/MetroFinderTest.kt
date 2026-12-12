package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroFinderTest {
    private val names = listOf(
        FinderName("store", "App Store", "app store"),
        FinderName("tools", "Maps Tools", "maps tools"),
        FinderName("notes", "Map Notes", "map notes"),
        FinderName("mail", "Máil", "mail"),
        FinderName("world", "World Maps", "world maps"),
        FinderName("city", "City Maps", "city maps"),
        FinderName("numbers", "1Password", "1password"),
        FinderName("symbols", "!Recorder", "!recorder"),
        FinderName("nonlatin", "地图", "地图"),
        FinderName("transliterated", "音楽", "yin le"),
    )

    @Test fun matchesAllWordStartsAndRanksNameStartsFirstThenWeightThenAlphabetically() {
        val weights = mapOf("city" to 50.0, "world" to 50.0, "tools" to 1.0)
        val results = findMetroApps(names, "map", weights)
        assertEquals(listOf("tools", "notes", "city", "world"), results.matches.map { it.key })
        assertEquals(setOf('s'), results.nextLetters)
        assertEquals(setOf('i', 'p'), findMetroApps(names, "ma").nextLetters)
        assertTrue(findMetroApps(names, "aps").matches.isEmpty())
        assertTrue('s' in findMetroApps(names, "").nextLetters)
        assertEquals("store", findMetroApps(names, "sto").matches.single().key)
    }

    @Test fun listsAlphabeticallyWithoutQueryAndOnlyOffersFeasibleAsciiLetters() {
        val results = findMetroApps(names, "", mapOf("mail" to 9.0))
        assertEquals(names.sortedWith(finderAlphabeticalOrder), results.matches)
        assertEquals(setOf('a', 'c', 'l', 'm', 'n', 'r', 's', 't', 'w', 'y'), results.nextLetters)
    }

    @Test fun listsOtherStartingCharactersAndSupportsSingleMatch() {
        val results = findMetroApps(names, MetroOtherQuery)
        assertEquals(setOf("numbers", "symbols", "nonlatin"), results.matches.map { it.key }.toSet())
        assertTrue(results.nextLetters.isEmpty())
        val single = findMetroApps(names, "mail")
        assertEquals("mail", single.matches.single().key)
        assertTrue(single.nextLetters.isEmpty())
        assertEquals("transliterated", findMetroApps(names, "yin").matches.single().key)
    }
}
