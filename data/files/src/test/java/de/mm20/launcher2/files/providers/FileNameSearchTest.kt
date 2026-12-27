package de.mm20.launcher2.files.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameSearchTest {
    private fun ranked(query: String, vararg names: String) =
        rankNames(query, names.toList()).map { names[it.first] }

    @Test
    fun splitsAtAnyWhitespace() {
        assertEquals(listOf("lease", "pdf"), queryWords("  lease \t pdf "))
        assertEquals(emptyList<String>(), queryWords("   "))
    }

    @Test
    fun matchesEveryWordAnywhere() {
        assertEquals(listOf("%lease%", "%pdf%"), likePatterns(listOf("lease", "pdf")))
        assertTrue(nameMatches("Signed_lease-2025.pdf", listOf("pdf", "Lease")))
        assertFalse(nameMatches("Signed_lease-2025.pdf", listOf("lease", "doc")))
    }

    @Test
    fun escapesWildcards() {
        assertEquals(listOf("%100\\%%", "%a\\_b%", "%c\\\\d%"), likePatterns(listOf("100%", "a_b", "c\\d")))
    }

    @Test
    fun shortQueriesMatchTheStart() {
        assertEquals(listOf("cv%"), likePatterns(listOf("cv")))
        assertEquals(listOf("a%", "%b%"), likePatterns(listOf("a", "b")))
        assertEquals(listOf("%/abc%"), likePatterns(listOf("abc"), start = "%/"))
        assertEquals(listOf("%abcd%"), likePatterns(listOf("abcd"), start = "%/"))
        assertTrue(nameMatches("CV 2025.pdf", listOf("cv")))
        assertFalse(nameMatches("my cv.pdf", listOf("cv")))
    }

    @Test
    fun scoresWordsInAnyOrder() {
        for (query in listOf("lease pdf", "pdf lease")) {
            val (_, score) = rankNames(query, listOf("signed_lease-2025.pdf")).single()
            assertEquals(1f, score.score, 0.001f)
        }
    }

    @Test
    fun ranksStartsThenWholeWordsThenTheGivenOrder() {
        assertEquals(
            listOf("lease.pdf", "leases.pdf", "release.pdf"),
            ranked("lease", "release.pdf", "leases.pdf", "lease.pdf"),
        )
        assertEquals(
            listOf("lease pdf.txt", "new_lease.pdf", "old_lease.pdf", "leasehold.pdf", "release.pdf"),
            ranked("lease pdf", "release.pdf", "new_lease.pdf", "leasehold.pdf", "old_lease.pdf", "lease pdf.txt"),
        )
    }
}
