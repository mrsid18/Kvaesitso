package de.mm20.launcher2.semantic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTest {
    @Test
    fun keepsShortTextWhole() {
        assertEquals(listOf("---\ntags: a\n---\nBody"), splitIntoPassages("t", "---\ntags: a\n---\nBody\n"))
    }

    @Test
    fun givesATitleWithoutTextOnePassage() {
        assertEquals(listOf(""), splitIntoPassages("Maps", "  \n "))
        assertEquals(emptyList<String>(), splitIntoPassages(" ", ""))
    }

    @Test
    fun splitsBeforeHeadingsAndBetweenParagraphs() {
        val first = "a".repeat(600)
        val second = "b".repeat(300)
        val third = "c".repeat(600)

        assertEquals(listOf(first, "## $second\n\n$third"), splitIntoPassages("t", "$first\n## $second\n\n$third"))
        assertEquals(listOf("$first\n\n$second", third), splitIntoPassages("t", "$first\n\n$second\n\n$third"))
    }

    @Test
    fun splitsBetweenSentencesAndWords() {
        val sentences = splitIntoPassages("t", "This is a sentence of some length. ".repeat(100))
        assertTrue(sentences.size > 3)
        assertTrue(sentences.all { it.length <= 1000 && it.endsWith("length.") })

        val words = splitIntoPassages("t", "word ".repeat(500))
        assertTrue(words.all { passage -> passage.length <= 1000 && passage.split(' ').all { it == "word" } })
    }

    @Test
    fun neverSplitsASurrogatePair() {
        val text = "x" + "😀".repeat(1200)
        val passages = splitIntoPassages("t", text)

        assertEquals(text, passages.joinToString(""))
        assertTrue(passages.none { it.first().isLowSurrogate() || it.last().isHighSurrogate() })
        assertFalse(snippet("t", text).dropLast(1).last().isHighSurrogate())
    }

    @Test
    fun limitsThePassagesOfAnEntry() {
        assertEquals(200, splitIntoPassages("t", "word ".repeat(100_000)).size)
    }

    @Test
    fun makesASnippetOfOneLineWithoutTheTitle() {
        assertEquals("Buy milk and eggs", snippet("Shopping", "# Shopping\n\nBuy milk\n and eggs"))
        assertEquals("Mapstone is a village", snippet("Maps", "Mapstone is a village"))
        assertEquals("", snippet("Maps", ""))

        val long = snippet("t", "word ".repeat(100))
        assertTrue(long.length <= 160)
        assertTrue(long.endsWith("word…"))
    }

    @Test
    fun leavesOutCommonWordsUnlessNothingElseIsLeft() {
        assertEquals(listOf("find", "way", "home"), queryWords("How to find the way home"))
        assertEquals(listOf("the"), queryWords("to the"))
        assertEquals(listOf("maps", "a"), queryWords("maps a"))
    }

    @Test
    fun leavesNothingOfTheQuerySyntaxInAnExpression() {
        val words = queryWords("\"C++\" OR NEAR(x* -y:z) 'q")

        assertEquals(listOf("c", "near", "x", "y", "z", "q"), words)
        assertEquals("\"c\" \"near\" \"x\" \"y\" \"z\" \"q*\"", matchExpression(words, any = false))
        assertEquals("\"and\" OR \"not*\"", matchExpression(listOf("and", "not"), any = true))
        assertEquals(emptyList<String>(), queryWords("\"*-()"))
        assertEquals(listOf("café", "東京"), queryWords("Café 東京!"))
    }

    @Test
    fun countsWordsInTheTitleMore() {
        // Word 0 in the title and twice in the text, word 1 nowhere
        assertEquals(0.5f, wordScore("0 0 0 4 1 0 3 4 1 0 9 4", words = 2), 0.001f)
        assertEquals(1f / 3, wordScore("1 0 0 4", words = 1), 0.001f)
        assertEquals(1f, wordScore("0 0 0 4 0 1 5 4", words = 2), 0.001f)
    }
}
