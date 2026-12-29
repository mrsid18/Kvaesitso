package de.mm20.launcher2.search

import org.junit.Assert
import org.junit.Test

class ResultScoreTest {

    private fun score(query: String, term: String): Float =
        ResultScore.from(query, primaryFields = listOf(term)).score

    private fun matches(query: String, term: String): Boolean =
        score(query, term) >= ResultScore.MatchThreshold

    @Test
    fun exactMatchScoresOne() {
        Assert.assertEquals(1f, score("chrome", "chrome"), 0f)
    }

    @Test
    fun emptyQueryMatchesEverything() {
        Assert.assertEquals(1f, score("", "chrome"), 0f)
    }

    @Test
    fun matchesSubstrings() {
        Assert.assertTrue(matches("chr", "chrome"))
        Assert.assertTrue(matches("hrom", "chrome"))
        Assert.assertTrue(matches("music", "yt music"))
    }

    @Test
    fun findsWholeQueryAnywhere() {
        Assert.assertTrue(score("pass", "citypass") >= 0.95f)
        // The letters of "pass" also appear scattered before the word itself
        Assert.assertEquals(1f, score("pass", "paris city pass"), 0f)
    }

    @Test
    fun matchesAbbreviations() {
        Assert.assertTrue(matches("ytm", "yt music"))
        Assert.assertTrue(matches("pstr", "play store"))
        Assert.assertTrue(matches("ktso", "kvaesitso"))
        Assert.assertTrue(matches("ggl", "google"))
        Assert.assertTrue(matches("cnt", "contacts"))
    }

    @Test
    fun toleratesTypos() {
        // Neither query is a subsequence of its label, so these can only match by similarity.
        Assert.assertTrue(matches("settimgs", "settings"))
        Assert.assertTrue(matches("chorme", "chrome"))
    }

    @Test
    fun toleratesDroppedCharacters() {
        Assert.assertTrue(matches("chrme", "chrome"))
        Assert.assertTrue(matches("settngs", "settings"))
    }

    @Test
    fun toleratesTyposInOneWordOfAName() {
        Assert.assertTrue(matches("calender", "google calendar"))
        Assert.assertTrue(matches("smiht", "john smith"))
        Assert.assertTrue(matches("jhon smiht", "john smith"))
        Assert.assertTrue(matches("mpas", "google maps"))
    }

    @Test
    fun findsWordsInAnyOrder() {
        Assert.assertTrue(matches("maps google", "google maps"))
        Assert.assertTrue(matches("smith jo", "john smith"))
    }

    @Test
    fun wordMatchesStayInTheTypoBand() {
        // Even words that are all typed correctly are a guess when they are out of order
        listOf("maps google" to "google maps", "calender" to "google calendar").forEach { (q, t) ->
            val score = score(q, t)
            Assert.assertTrue("$q $score", score >= ResultScore.MatchThreshold && score < 0.9f)
        }
    }

    @Test
    fun everyWordHasToMatch() {
        Assert.assertFalse(matches("maps amazon", "google maps"))
        Assert.assertFalse(matches("calender work", "google calendar"))
    }

    @Test
    fun rejectsUnrelatedNames() {
        listOf(
            "sams" to "rosamund",
            "calender" to "google calculator",
            "maps" to "paris pass",
            "note" to "notification",
            "mail" to "google maps",
            "mail" to "mall of america",
            "work" to "microsoft word",
            "smith" to "john smythe-jones",
            "photos" to "phone",
            "clock" to "cloud drive",
        ).forEach { (query, term) ->
            Assert.assertEquals("$query in $term", 0f, score(query, term), 0f)
        }
    }

    @Test
    fun rejectsUnrelatedLabels() {
        Assert.assertFalse(matches("chrome", "calendar"))
        Assert.assertFalse(matches("maps", "settings"))
    }

    @Test
    fun noTypoCorrectionForShortQueries() {
        // Similar enough by Jaro-Winkler, but two characters are too little to guess a typo from.
        Assert.assertFalse(matches("ab", "a"))
    }

    @Test
    fun ranksPrefixOverScatteredOverTypo() {
        // Only the matched window is scored, so an exact match and a prefix match tie, as they
        // did when every substring match saturated to 1. Usage weights decide between them.
        val exact = score("chrome", "chrome")
        val prefix = score("chrome", "chrome beta")
        val scattered = score("chrome", "cash register over media")
        val typo = score("chorme", "chrome")
        Assert.assertEquals(exact, prefix, 0f)
        Assert.assertTrue("prefix $prefix > scattered $scattered", prefix > scattered)
        Assert.assertTrue("scattered $scattered > typo $typo", scattered > typo)
    }

    @Test
    fun literalMatchOutranksCloseTypo() {
        // A near-perfect typo still ranks below a loose literal match.
        Assert.assertTrue(score("settimgs", "settings") < score("stg", "settings"))
    }

    @Test
    fun primaryFieldOutranksIdenticalSecondaryField() {
        val primary = ResultScore.from("chrome", primaryFields = listOf("chrome"))
        val secondary = ResultScore.from("chrome", secondaryFields = listOf("chrome"))
        Assert.assertTrue(primary > secondary)
    }

    @Test
    fun noFieldsIsNotAMatch() {
        Assert.assertEquals(ResultScore.Zero, ResultScore.from("chrome"))
    }
}
