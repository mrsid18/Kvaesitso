package de.mm20.launcher2.contacts.providers

import org.junit.Assert
import org.junit.Test

class ContactMatchingTest {

    private var nextId = 0L

    /** Names are given normalized already */
    private fun contact(vararg names: String, numbers: List<String> = emptyList()) =
        IndexedContact(
            id = nextId++,
            rawIds = emptySet(),
            names = names.toList(),
            normalizedNames = names.toList(),
            numbers = numbers.map { digitsOf(it) },
        )

    private fun search(query: String, vararg contacts: IndexedContact): List<String> =
        matchContacts(query, contacts.toList()).map { it.names.first() }

    @Test
    fun keepsOnlyDigits() {
        Assert.assertEquals("491712345", digitsOf("+49 (171) 23-45"))
    }

    @Test
    fun findsWordsInAnyOrder() {
        val john = contact("john smith")
        Assert.assertEquals(listOf("john smith"), search("smith john", john))
        Assert.assertEquals(listOf("john smith"), search("sm jo", john))
    }

    @Test
    fun findsTypos() {
        Assert.assertEquals(listOf("john smith"), search("smiht", contact("john smith")))
    }

    @Test
    fun findsOtherNames() {
        val robert = contact("robert miller", "bobby")
        Assert.assertEquals(listOf("robert miller"), search("bobb", robert, contact("anna")))
    }

    @Test
    fun ranksByWhereTheQueryIs() {
        Assert.assertEquals(
            listOf("anna berg", "lena anders", "joanna", "a. n. other"),
            search(
                "an",
                contact("a. n. other"),
                contact("joanna"),
                contact("lena anders"),
                contact("anna berg"),
            )
        )
    }

    @Test
    fun findsPhoneNumbers() {
        val anna = contact("anna", numbers = listOf("+49 171 2345678"))
        Assert.assertEquals(listOf("anna"), search("2345", anna))
        Assert.assertEquals(listOf("anna"), search("171 23", anna))
        Assert.assertEquals(listOf("anna"), search("0171-234", anna))
        Assert.assertEquals(listOf("anna"), search("0049171", anna))
        Assert.assertEquals(listOf("anna"), search("+49 (171)", anna))
    }

    @Test
    fun ignoresPhoneNumbersForOtherQueries() {
        val anna = contact("anna", numbers = listOf("+49 171 2345678"))
        // Too few digits, also once the zeros are gone
        Assert.assertEquals(emptyList<String>(), search("17", anna))
        Assert.assertEquals(emptyList<String>(), search("007", anna))
        // Not a number
        Assert.assertEquals(emptyList<String>(), search("x2345", anna))
    }

    @Test
    fun ranksPhoneNumbersByPosition() {
        Assert.assertEquals(
            listOf("zoe", "adam"),
            search(
                "555",
                contact("adam", numbers = listOf("123 555")),
                contact("zoe", numbers = listOf("555 123")),
            )
        )
    }

    @Test
    fun takesTheBestTwenty() {
        val others = (10..40).map { contact("joanna $it") }.toTypedArray()
        val results = search("an", *others, contact("anna"))
        Assert.assertEquals(20, results.size)
        Assert.assertEquals("anna", results.first())
    }

    @Test
    fun rejectsUnrelatedNames() {
        Assert.assertEquals(emptyList<String>(), search("sams", contact("rosamund")))
    }
}
