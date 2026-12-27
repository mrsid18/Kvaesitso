package de.mm20.launcher2.ui.launcher.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class EventQueryTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(day: Int, h: Int, m: Int, zone: ZoneId = berlin) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)

    private fun millis(time: ZonedDateTime) = time.toInstant().toEpochMilli()

    @Test
    fun `the query changes at midnight and not before`() {
        assertEquals(EventQuery(at(11, 0, 0)), EventQuery(at(11, 23, 59)))
        assertNotEquals(EventQuery(at(11, 23, 59)), EventQuery(at(12, 0, 0)))
        assertEquals(millis(at(12, 0, 0)), EventQuery(at(12, 0, 0)).from)
        assertEquals(millis(at(14, 0, 0)), EventQuery(at(12, 0, 0)).to)
    }

    @Test
    fun `another zone on the same date is another query`() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val here = at(11, 12, 0)
        val there = here.withZoneSameInstant(kolkata)
        assertEquals(here.toLocalDate(), there.toLocalDate())
        assertNotEquals(EventQuery(here), EventQuery(there))
        assertEquals(millis(at(11, 0, 0, kolkata)), EventQuery(there).from)
        assertEquals(millis(at(13, 0, 0, kolkata)), EventQuery(there).to)
    }
}
