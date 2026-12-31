package de.mm20.launcher2.ui.launcher.widgets.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DraftRulesTest {
    private val friday = LocalDate.of(2026, 12, 11)
    private val english = dayWords(friday, Locale.US, "today", "tomorrow")
    private fun parse(text: String) = parseDraft(text, english, Locale.US)

    @Test
    fun aDayAtTheEndSetsTheDay() {
        assertEquals(Draft("Call the bank", 3), parse("call the bank Mon"))
        assertEquals(0, parse("pay rent friday").day)
        assertEquals(1, parse("pay rent tomorrow").day)
        assertEquals(6, parse("pay rent thurs").day)
    }

    @Test
    fun aDashIsDropped() {
        assertEquals(Draft("Send invoice", null), parse("- send invoice"))
    }

    @Test
    fun aDayAloneIsText() {
        assertEquals(Draft("Sunday", null), parse("sunday"))
        assertEquals("", parse("  - ").todo)
    }

    @Test
    fun daysWorkInTheLanguageOfTheDevice() {
        val german = dayWords(friday, Locale.GERMANY, "heute", "morgen")
        assertEquals(3, parseDraft("Bank anrufen Montag", german, Locale.GERMANY).day)
        assertEquals(1, parseDraft("Bank anrufen morgen", german, Locale.GERMANY).day)
        assertNull(parseDraft("Es ist so", german, Locale.GERMANY).day)
    }
}
