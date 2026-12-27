package de.mm20.launcher2.ui.launcher.pages.search

import de.mm20.launcher2.ui.launcher.today.DayPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchRulesTest {
    private val labels = listOf("Camera Pro", "Maps", "Mail", "Hail Maps")
    private val scores = listOf(0.9f, 0.96f, 0.97f, 0.98f)

    @Test
    fun prefixNeedsASpace() {
        assertEquals(SearchPrefix.Contact to "goli", splitPrefix("c goli"))
        assertEquals(SearchPrefix.Phone to "goli k", splitPrefix("P  goli k"))
        assertEquals(SearchPrefix.File to "report", splitPrefix("f report"))
        assertEquals(SearchPrefix.Event to "dentist", splitPrefix("e dentist"))
        assertEquals(SearchPrefix.Message to "goli", splitPrefix("m goli"))
        assertEquals(SearchPrefix.WhatsApp to "goli", splitPrefix("w goli"))
        assertEquals(SearchPrefix.Web to "c programming", splitPrefix("g c programming"))
        assertEquals(SearchPrefix.Maps to "airport", splitPrefix("n airport"))
        assertEquals(SearchPrefix.Contact to "", splitPrefix("c "))
        for (typed in listOf("", "c", "cgoli", "x goli", " c goli", "file manager"))
            assertEquals(null to typed, splitPrefix(typed))
    }

    @Test
    fun mostUsedCountsEachPrefixSeparately() {
        val counts = mapOf(
            "Phone|contact://1" to 2, "Phone|contact://2" to 5, "WhatsApp|contact://3" to 9,
            "Morning|contact://4" to 9, "Phone|contact://5" to 1,
        )
        assertEquals(listOf("contact://2", "contact://1"), mostUsedKeys(counts, SearchPrefix.Phone, 2))
        assertEquals(listOf("contact://3"), mostUsedKeys(counts, SearchPrefix.WhatsApp, 2))
        assertEquals(emptyList<String>(), mostUsedKeys(counts, SearchPrefix.Message, 2))
    }

    @Test
    fun prefixNamesDontOverlapDayParts() =
        assertEquals(emptySet<String>(), SearchPrefix.entries.map { it.name }.toSet() intersect DayPart.entries.map { it.name }.toSet())

    @Test
    fun blankQueryHasNoBestMatch() {
        assertNull(bestMatchIndex("", labels, scores))
        assertNull(bestMatchIndex("  ", labels, scores))
    }

    @Test
    fun noMatchesHasNoBestMatch() = assertNull(bestMatchIndex("x", emptyList(), emptyList()))

    @Test
    fun prefixBeatsHigherScore() = assertEquals(1, bestMatchIndex("ma", labels, scores))

    @Test
    fun prefixIsCaseInsensitiveAndFirstWins() = assertEquals(2, bestMatchIndex("MAI", labels, scores))

    @Test
    fun withoutPrefixBestScoreWinsTiesKeepEngineOrder() {
        assertEquals(3, bestMatchIndex("ap", labels, scores))
        assertEquals(0, bestMatchIndex("zz", listOf("a", "b"), listOf(0.9f, 0.9f)))
    }

    @Test
    fun passOpensTheHighestScoringApp() {
        val names = listOf("Password generator", "Priority Pass", "Samsung Pass", "ClassPass", "My CityPASS")
        assertEquals(2, bestMatchIndex("pass", names, listOf(1f, 0.9f, 0.95f, 0.95f, 0.8f)) { it > 0 })
    }

    @Test
    fun nearlyCompleteNameWinsUnlessAnAppStartsWithTheQuery() {
        val names = listOf("Password generator", "Passy", "Priority Pass", "Passbook")
        val scores = listOf(1f, 0.9f, 0.95f, 0.8f)
        assertEquals(1, bestMatchIndex("pass", names, scores) { it == 2 })
        assertEquals(3, bestMatchIndex("pass", names, scores) { it >= 2 })
    }

    @Test
    fun weakAppIsFilteredBeforeChoosingWhatEnterOpens() {
        val names = listOf("Google", "Goli Grading")
        val shown = withoutWeakMatches("goli", names)
        val best = bestMatchIndex("goli", shown.map { names[it] }, shown.map { 1f }) { shown[it] == 0 }
        assertEquals("Goli Grading", names[shown[best!!]])
    }

    @Test
    fun ghostIsTheRestOfTheName() {
        assertEquals("ps", ghostFor("Ma", "Maps"))
        assertEquals("", ghostFor("Maps", "Maps"))
        assertEquals("", ghostFor("ma", "Hail Maps"))
        assertEquals("", ghostFor("", "Maps"))
        assertEquals("", ghostFor("ma", null))
    }

    @Test
    fun ghostKeepsTheNamesOwnCase() = assertEquals("PS", ghostFor("ma", "MaPS"))

    @Test
    fun ghostSurvivesLengthChangingCaseMapping() {
        // "İ".lowercase() is two chars; slicing must still use the original name.
        assertEquals("stanbul", ghostFor("İ", "İstanbul"))
        assertEquals("stanbul", ghostFor("i", "İstanbul"))
        assertEquals("", ghostFor("x", "İstanbul"))
    }

    @Test
    fun fieldSizeShrinksWithTypedAndGhost() {
        assertEquals(68, fieldTextSizeSp(0, 4))
        assertEquals(68, fieldTextSizeSp(3, 6))
        assertEquals(40, fieldTextSizeSp(3, 7))
        assertEquals(40, fieldTextSizeSp(9, 9))
        assertEquals(28, fieldTextSizeSp(10, 9))
    }

    @Test
    fun enterTargets() {
        assertEquals(EnterTarget.Match, enterTarget("ma", true, true, false, true))
        assertEquals(EnterTarget.Action, enterTarget("ma", false, true, false, true))
        assertEquals(EnterTarget.None, enterTarget("ma", false, false, false, true))
        assertEquals(EnterTarget.None, enterTarget("", true, true, false, true))
        assertEquals(EnterTarget.None, enterTarget("ma", true, true, true, true))
        assertEquals(EnterTarget.None, enterTarget("ma", true, true, false, false))
    }

    @Test
    fun notes() {
        assertEquals(SearchNote.Hint, searchNote("", null, null, false, null, true))
        assertEquals(SearchNote.Result("= 4"), searchNote("2+2", "Maps", null, false, "= 4", true))
        assertEquals(SearchNote.Opens("Maps"), searchNote("ma", "Maps", "t", false, null, true))
        assertEquals(SearchNote.NoMatchesWeb, searchNote("zz", null, "Web", true, null, true))
        assertEquals(SearchNote.NoMatchesAction("Timer"), searchNote("t5", null, "Timer", false, null, true))
        assertEquals(SearchNote.NoMatches, searchNote("zz", null, null, false, null, true))
        assertEquals(SearchNote.Silent, searchNote("ma", "Maps", "Web", true, null, false))
        assertEquals(SearchNote.NoMatches, searchNote("zz", null, "Web", true, null, false))
    }

    @Test
    fun filterPutsPrefixesFirst() {
        val labels = listOf("google maps", "maps", "my files", "youtube music")
        fun names(query: String) = filterLabels(query, labels).map { labels[it] }
        assertEquals(listOf("maps", "google maps"), names("maps"))
        assertEquals(listOf("youtube music"), names("ytm"))
        assertEquals(listOf("my files"), names("my f"))
        assertEquals(emptyList<String>(), names("xq"))
        assertEquals(labels, names(""))
    }

    @Test
    fun findsAWordInsideAName() {
        val labels = listOf("citypass", "paris city pass", "passwords", "maps")
        assertEquals(
            listOf("passwords", "paris city pass", "citypass"),
            filterLabels("pass", labels).map { labels[it] },
        )
        // Letters scattered over word starts don't beat the word itself
        assertEquals(listOf(1), filterLabels("pass", listOf("paris stories", "citypass")))
    }

    @Test
    fun hidesWeakMatchesNextToAnExactOne() {
        fun names(query: String, vararg labels: String) =
            withoutWeakMatches(query, labels.toList()).map { labels[it] }
        assertEquals(listOf("Goli"), names("goli", "Goli", "Google", "Pete · Great 3 piece sectional couch living"))
        assertEquals(listOf("Goli Grading", "Mangoli"), names("goli", "Goli Grading", "Mangoli", "Google"))
        assertEquals(listOf("Gmail", "Google Maps"), names("gm", "Gmail", "Nekogram", "Gemini", "Google Maps", "Grimaldi's Pizzeria"))
        assertEquals(listOf("YTM Desktop", "YT Music"), names("ytm", "YTM Desktop", "YT Music", "NYTimes"))
        // Without an exact match the guesses stay
        assertEquals(listOf("Google"), names("goli", "Google"))
    }

    @Test
    fun keepsNamesWithEveryWordInAnotherOrder() {
        fun names(query: String, vararg labels: String) =
            withoutWeakMatches(query, labels.toList()).map { labels[it] }
        assertEquals(listOf("Signed_lease-2025.pdf"), names("lease pdf", "Signed_lease-2025.pdf"))
        assertEquals(
            listOf("lease pdf notes.txt", "Signed_lease-2025.pdf", "pdf of the release.png"),
            names("lease pdf", "lease pdf notes.txt", "Signed_lease-2025.pdf", "pdf of the release.png", "lease.txt"),
        )
        // A letter or two in the middle of a word is chance
        assertEquals(listOf("my files"), names("my f", "my files", "army of one"))
    }
}
