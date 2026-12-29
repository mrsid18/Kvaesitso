package de.mm20.launcher2.ui.launcher.pages.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankingTest {
    private val labels = listOf("camera pro", "maps", "mail", "hail maps")

    private fun contact(label: String) = RankInput(label)
    private fun app(label: String, weight: Float = 0f) = RankInput(label, isApp = true, weight = weight)

    private fun ranked(query: String, inputs: List<RankInput>) =
        rank(query, inputs).map { inputs[it.index].label }

    private fun best(query: String, inputs: List<RankInput>) =
        bestOf(rank(query, inputs))?.let { inputs[it.index].label }

    private fun best(query: String, labels: List<String>, isApp: (Int) -> Boolean = { false }) =
        best(query, labels.mapIndexed { i, label -> RankInput(label, isApp = isApp(i)) })

    /** The names that aren't weak, in the order given */
    private fun strong(query: String, vararg labels: String) =
        strongOf(rank(query, labels.map { RankInput(it) })).map { it.index }.sorted()
            .map { labels[it] }

    @Test
    fun kinds() {
        fun kind(query: String, label: String) = rank(query, listOf(RankInput(label))).single().kind
        assertEquals(MatchKind.Exact, kind("maps", "maps"))
        assertEquals(MatchKind.NamePrefix, kind("ma", "maps"))
        assertEquals(MatchKind.WordPrefix, kind("ma", "google maps"))
        assertEquals(MatchKind.WordPrefix, kind("city pa", "paris city pass"))
        assertEquals(MatchKind.WordPrefix, kind("pass", "compass pass"))
        assertEquals(MatchKind.Contains, kind("pass", "citypass"))
        assertEquals(MatchKind.AllWords, kind("maps goo", "google maps"))
        assertEquals(MatchKind.Abbreviation, kind("goma", "google maps"))
        assertEquals(MatchKind.Fuzzy, kind("ytm", "youtube music"))
        assertEquals(MatchKind.Other, kind("xq", "maps"))
    }

    @Test
    fun blankQueryRanksNothing() {
        assertTrue(rank("", labels.map { RankInput(it) }).isEmpty())
        assertNull(best("  ", labels))
    }

    @Test
    fun noInputsHaveNoBest() = assertNull(best("x", emptyList<RankInput>()))

    @Test
    fun prefixBeatsOtherMatchesAndFirstWins() {
        assertEquals("maps", best("ma", labels))
        assertEquals("mail", best("mai", labels))
    }

    @Test
    fun withoutPrefixTheKindDecidesTiesKeepTheOrderGiven() {
        assertEquals(listOf("maps", "hail maps", "camera pro", "mail"), ranked("ap", labels.map { RankInput(it) }))
        assertEquals("maps", best("ap", labels))
        assertEquals("a", best("zz", listOf("a", "b")))
    }

    @Test
    fun passOpensTheMostUsedOfEqualApps() {
        val inputs = listOf(
            contact("password generator"), app("priority pass"), app("samsung pass", weight = 0.5f),
            app("classpass"), app("my citypass"),
        )
        assertEquals("samsung pass", best("pass", inputs))
    }

    @Test
    fun nearlyCompleteNameWinsUnlessAnAppStartsWithTheQuery() {
        val names = listOf("password generator", "passy", "priority pass", "passbook")
        assertEquals("passy", best("pass", names) { it == 2 })
        assertEquals("passbook", best("pass", names) { it >= 2 })
    }

    @Test
    fun weakAppIsNotWhatEnterOpens() =
        assertEquals("goli grading", best("goli", listOf("google", "goli grading")) { it == 0 })

    @Test
    fun weakMatchesNextToARealOne() {
        assertEquals(listOf("goli"), strong("goli", "goli", "google", "pete · great 3 piece sectional couch living"))
        assertEquals(listOf("goli grading", "mangoli"), strong("goli", "goli grading", "mangoli", "google"))
        assertEquals(listOf("gmail", "google maps"), strong("gm", "gmail", "nekogram", "gemini", "google maps", "grimaldi's pizzeria"))
        assertEquals(listOf("ytm desktop", "yt music"), strong("ytm", "ytm desktop", "yt music", "nytimes"))
        // Without a real match the guesses stay
        assertEquals(listOf("google"), strong("goli", "google"))
        // Every word or an abbreviation doesn't make the guesses weak
        assertEquals(listOf("google maps", "youtube music"), strong("maps goo", "google maps", "youtube music"))
        assertEquals(listOf("yt music", "nytimes"), strong("ytm", "yt music", "nytimes"))
    }

    @Test
    fun keepsNamesWithEveryWordInAnotherOrder() {
        assertEquals(listOf("signed_lease-2025.pdf"), strong("lease pdf", "signed_lease-2025.pdf"))
        assertEquals(
            listOf("lease pdf notes.txt", "signed_lease-2025.pdf", "pdf of the release.png"),
            strong("lease pdf", "lease pdf notes.txt", "signed_lease-2025.pdf", "pdf of the release.png", "lease.txt"),
        )
        // A letter or two in the middle of a word is chance
        assertEquals(listOf("my files"), strong("my f", "my files", "army of one"))
    }

    @Test
    fun namesComeAheadOfTheMiddleOfOne() =
        assertEquals(
            listOf("sam", "sam lee", "rosamund"),
            ranked("sam", listOf(app("rosamund"), contact("sam lee"), contact("sam"))),
        )

    @Test
    fun exactNameBeatsALongerApp() {
        val inputs = listOf(app("moment"), contact("mom"))
        assertEquals("mom", best("mom", inputs))
        assertEquals("moment", best("mo", inputs))
    }

    @Test
    fun theMiddleOfAnAppDoesntBeatAWordOfAContact() {
        assertEquals("anna smith", best("smi", listOf(app("locksmith"), contact("anna smith"))))
        assertEquals("smile", best("smi", listOf(contact("smith jones"), app("smile"))))
    }

    @Test
    fun wordPrefixComesAheadOfManyWeakerApps() {
        val apps = (1..5).map { app("locksmith $it", weight = 1f) } + (1..5).map { app("system info $it", weight = 1f) }
        assertEquals("anna smith", ranked("smi", apps + contact("anna smith")).first())
    }

    @Test
    fun tagHitIsNotWeak() {
        val inputs = listOf(RankInput("food scanner"), RankInput("zomato", isApp = true, isFoundOtherwise = true))
        val zomato = strongOf(rank("food", inputs)).single { it.index == 1 }
        assertEquals(MatchKind.Contains, zomato.kind)
    }

    @Test
    fun guessesStayWhenTheRealMatchIsFilteredOut() {
        // "p jon" leaves out contacts without a number, here the first
        val withNumber = rank("jon", listOf(contact("jon"), contact("jhon"))).filter { it.index == 1 }
        assertEquals(1, bestOf(withNumber)?.index)
    }

    @Test
    fun tagDoesNotLowerABetterNameMatch() =
        assertEquals(MatchKind.NamePrefix, rank("food", listOf(RankInput("food scanner", isFoundOtherwise = true))).single().kind)

    @Test
    fun usageBreaksTiesWithinAKindOnly() {
        assertEquals(listOf("mail", "maps"), ranked("ma", listOf(app("maps"), app("mail", weight = 0.5f))))
        assertEquals(
            listOf("city pass", "paris stories"),
            ranked("pass", listOf(app("paris stories", weight = 1f), contact("city pass"))),
        )
    }

    @Test
    fun trailingSpaceIsIgnored() =
        assertEquals(MatchKind.Exact, rank("sam ", listOf(contact("sam"))).single().kind)

    @Test
    fun whatWasChosenComesFirstEvenBeforeAnExactName() {
        val inputs = listOf(contact("ma"), app("mail"), RankInput("google maps", isApp = true, isChosen = true))
        assertEquals("google maps", ranked("ma", inputs).first())
        assertEquals("google maps", best("ma", inputs))
    }

    @Test
    fun aChosenGuessStaysAndMakesNoOtherOneWeak() {
        fun strong(vararg inputs: RankInput) =
            strongOf(rank("ytm", inputs.toList())).map { inputs[it.index].label }

        val chosen = RankInput("youtube music", isChosen = true)
        assertEquals(listOf("youtube music", "ytm desktop"), strong(RankInput("ytm desktop"), chosen))
        assertEquals("youtube music", best("ytm", listOf(RankInput("ytm desktop"), chosen)))
        assertEquals(listOf("youtube music", "nytimes"), strong(RankInput("nytimes"), chosen))
        assertFalse(rank("ytm", listOf(chosen)).single().isReal)
    }

    @Test
    fun anotherNameCountsAtBestAsAWord() {
        fun kind(query: String, vararg otherNames: String) =
            rank(query, listOf(RankInput("robert smith", otherNames = otherNames.toList()))).single().kind
        assertEquals(MatchKind.WordPrefix, kind("bob", "bob"))
        assertEquals(MatchKind.WordPrefix, kind("bo", "bobby"))
        assertEquals(MatchKind.Contains, kind("obb", "bobby"))
        // The label's own match is not lowered
        assertEquals(MatchKind.NamePrefix, kind("rob", "robbie"))
    }

    @Test
    fun aNicknameBeatsGuessesButNotAnExactName() {
        val bob = RankInput("robert smith", otherNames = listOf("bob"))
        assertEquals("robert smith", best("bob", listOf(app("b o backup"), bob)))
        assertEquals("bob", best("bob", listOf(bob, contact("bob"))))
    }

    @Test
    fun theScoreOfAnotherNameCounts() {
        // By its label alone, the little usage would not make up for a score of 0
        val inputs = listOf(
            contact("anna bobson"),
            RankInput("robert smith", weight = 0.2f, otherNames = listOf("bob")),
        )
        assertEquals(listOf("robert smith", "anna bobson"), ranked("bob", inputs))
    }

    @Test
    fun phoneNumbers() {
        val numbers = listOf("+49 170 555-1234")
        for (query in listOf("555", "555 12", "(170) 555", "+49170", "0170 555", "1.7.0"))
            assertTrue(query, matchesPhoneNumber(query, numbers))
        for (query in listOf("55", "556", "call 555", "007", "000", "+-()", ""))
            assertFalse(query, matchesPhoneNumber(query, numbers))
        assertTrue(matchesPhoneNumber("007", listOf("1007")))
        assertFalse(matchesPhoneNumber("555", emptyList()))
    }

    @Test
    fun plainNumbers() {
        for (query in listOf("2048", " 7 ", "1,000", "3.14", "-5"))
            assertTrue(query, isPlainNumber(query))
        for (query in listOf("2+2", "5 km", "0x1F", "555-1234", "", "pi", "."))
            assertFalse(query, isPlainNumber(query))
    }
}
