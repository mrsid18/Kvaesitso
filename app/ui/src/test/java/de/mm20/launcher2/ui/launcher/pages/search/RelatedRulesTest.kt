package de.mm20.launcher2.ui.launcher.pages.search

import de.mm20.launcher2.semantic.SemanticMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RelatedRulesTest {
    private fun match(source: String, id: String, snippet: String = "text") = SemanticMatch(source, id, id, snippet, 1f)

    @Test
    fun asksFromThreeCharacters() {
        assertNull(relatedQuery(""))
        assertNull(relatedQuery("br"))
        assertNull(relatedQuery("  br  "))
        assertEquals("bra", relatedQuery("bra"))
        assertEquals("brake problem", relatedQuery(" brake problem "))
    }

    @Test
    fun doesNotAskWithAPrefix() {
        assertNull(relatedQuery("c goli"))
        assertNull(relatedQuery("g brake problem"))
        assertEquals("cargo", relatedQuery("cargo"))
    }

    @Test
    fun leavesOutUnknownSourcesAndWhatCanNotBeResolved() {
        val matches = listOf(
            match("apps", "maps"),
            match("mail", "maps"),
            match("notes", "Car.md"),
            match("apps", "hidden"),
            match("notes", "gone.md"),
            match("notes", "Empty.md", snippet = ""),
        )
        val found = resolveRelated(
            matches,
            app = { id -> "app $id".takeIf { id != "hidden" } },
            note = { match -> "note ${match.id}".takeIf { match.id != "gone.md" } },
        )
        assertEquals(listOf("app maps", "note Car.md"), found)
    }

    @Test
    fun leavesOutWhatIsOnScreenAndShowsThree() {
        val related = listOf("a", "b", "c", "d", "e", "f")
        assertEquals(listOf("a", "b", "c"), shownRelated(related, emptySet()) { it })
        assertEquals(listOf("b", "d", "e"), shownRelated(related, setOf("a", "c")) { it })
        assertEquals(emptyList<String>(), shownRelated(related, related.toSet()) { it })
    }
}
