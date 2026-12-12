package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroSearchTest {
    @Test fun completionUsesTheDisplayedNameAndOriginalAccentBoundaries() {
        assertEquals("ps", metroCompletion("mA", "Maps", rtlLayout = false))
        assertEquals(" Santé", metroCompletion("cafe", "Cafe\u0301 Santé", rtlLayout = false))
        assertEquals(" Santé", metroCompletion("café", "Café Santé", rtlLayout = false))
        assertEquals(" Maps", metroCompletion("STRASSE", "Straße Maps", rtlLayout = false))
        assertEquals("", metroCompletion("STRAS", "Straße Maps", rtlLayout = false))
        assertEquals("", metroCompletion("map", "City Maps", rtlLayout = false))
        assertEquals("", metroCompletion("maps", "Maps", rtlLayout = false))
        assertEquals("", metroCompletion("", "Maps", rtlLayout = false))
    }

    @Test fun completionDoesNotGuessForRtlOrMixedDirection() {
        assertEquals("", metroCompletion("ma", "Maps", rtlLayout = true))
        assertEquals("", metroCompletion("خر", "خرائط", rtlLayout = false))
        assertEquals("", metroCompletion("ma", "Maps אבג", rtlLayout = false))
        assertEquals("", metroCompletion("ma", "Ma\u202Eps", rtlLayout = false))
    }

    @Test fun finderCarriesLettersButNotTheOtherNamesKey() {
        assertEquals("ma", metroSearchQueryFromFinder("ma"))
        assertEquals("", metroSearchQueryFromFinder(""))
        assertEquals("", metroSearchQueryFromFinder(MetroOtherQuery))
    }

    @Test fun querySizeChangesAtThePrototypeBoundaries() {
        assertEquals(68, metroQuerySize(""))
        assertEquals(68, metroQuerySize("a".repeat(8) + "😀"))
        assertEquals(40, metroQuerySize("a".repeat(10)))
        assertEquals(40, metroQuerySize("a".repeat(18)))
        assertEquals(28, metroQuerySize("a".repeat(19)))
    }

    @Test fun groupsAreOrderedFromTheQueryAndOmitTheFeaturedResult() {
        val results = MetroSearchResults("ma", mapOf(
            MetroSearchGroup.Actions to listOf("web"),
            MetroSearchGroup.Contacts to listOf("contact"),
            MetroSearchGroup.Apps to listOf("Maps", "Mail"),
            MetroSearchGroup.Calendar to listOf("event"),
        ), initialResultsReady = true)

        assertEquals("Maps", results.bestMatch)
        assertEquals(listOf(
            MetroSearchGroup.Apps to listOf("Mail"),
            MetroSearchGroup.Calendar to listOf("event"),
            MetroSearchGroup.Contacts to listOf("contact"),
            MetroSearchGroup.Actions to listOf("web"),
        ), results.groupsFromQuery)
    }

    @Test fun enterUsesTheExactResultOnScreenAndNeverAStaleResult() {
        val app = Any()
        val web = Any()
        val first = MetroSearchResults("ma", mapOf(MetroSearchGroup.Actions to listOf(web)), initialResultsReady = false)
        val current = MetroSearchResults("ma", mapOf(MetroSearchGroup.Apps to listOf(app)), initialResultsReady = true)

        assertSame(first.bestMatch, first.enterTarget(true, first, "ma"))
        assertSame(current.bestMatch, current.enterTarget(true, current, "ma"))
        assertNull(current.enterTarget(true, first, "ma"))
        assertNull(current.enterTarget(true, current, "map"))
        assertNull(current.enterTarget(false, current, "ma"))
        assertNull(current.enterTarget(true, null, "ma"))
    }

    @Test fun onlyAnEnabledWebSearchActionIsOfferedForEmptyResults() {
        val actions = mapOf(MetroSearchGroup.Actions to listOf("share", "search provider"))
        val pending = MetroSearchResults("query", actions, initialResultsReady = false) { it == "search provider" }
        val empty = MetroSearchResults("query", actions, initialResultsReady = true) { it == "search provider" }
        val tools = MetroSearchResults("1+1", mapOf(MetroSearchGroup.Calculator to listOf("2")), initialResultsReady = true)

        assertFalse(pending.noMatches)
        assertNull(pending.webSearch)
        assertTrue(empty.noMatches)
        assertEquals("search provider", empty.webSearch)
        assertFalse(tools.noMatches)
        assertNull(tools.enterTarget(true, tools, "1+1"))
    }

    @Test fun resultsFromThePreviousLettersStayVisibleButCannotBeLaunchedByEnter() {
        val previous = MetroSearchResults("ma", mapOf(MetroSearchGroup.Apps to listOf("Mail")), initialResultsReady = true)
        assertEquals("Mail", previous.bestMatch)
        assertNull(previous.enterTarget(true, previous, "map"))
    }

    @Test fun nothingIsPublishedBeforeAppsUnlessAppsAreFilteredOut() {
        assertFalse(metroAppsReady(enabled = true, apps = null))
        assertTrue(metroAppsReady(enabled = true, apps = emptyList<Any>()))
        assertTrue(metroAppsReady(enabled = false, apps = null))
    }
}
