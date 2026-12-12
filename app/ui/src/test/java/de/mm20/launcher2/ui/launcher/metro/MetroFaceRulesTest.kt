package de.mm20.launcher2.ui.launcher.metro

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroFaceRulesTest {
    private val day = LocalDate.of(2026, 5, 12)
    private val zone = ZoneId.of("America/Phoenix")
    private fun at(hour: Int, day: LocalDate = this.day) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    private fun note(id: String, post: Long) = MetroNotificationPreview(id, post, "Sender $id", "Text $id",
        redacted = false, canShowBadge = true, isGroupSummary = false, ongoing = false, media = false)

    @Test fun inboxCountsConversationsAndIgnoresNonBadgingRows() {
        val b = note("b", 2).copy(conversationKey = "thread")
        val c = note("c", 3).copy(conversationKey = "thread")
        assertNull(metroInbox(emptyList()))
        assertEquals(MetroFace("1", "Sender b", "Text b"), metroInbox(listOf(b))?.face(Int::toString))
        val inbox = metroInbox(listOf(b, c, note("a", 1), note("d", 4), note("e", 5),
            note("summary", 31).copy(isGroupSummary = true), note("ongoing", 19).copy(ongoing = true),
            note("media", 20).copy(media = true), note("no-badge", 21).copy(canShowBadge = false)))!!
        assertEquals(4, inbox.count)
        assertEquals(listOf("e", "d", "c"), inbox.latest.map { it.key })
        assertEquals(MetroFace("4", "Sender e", "Text e"), inbox.face(Int::toString))
    }

    @Test fun newestRedactedNotificationShowsOnlyCount() {
        val inbox = metroInbox(listOf(note("old", 1), note("private", 2).copy(redacted = true)))!!
        assertEquals(MetroFace("2"), inbox.face(Int::toString))
    }

    @Test fun agendaIgnoresPastStartsAndUsesNextTimedEventForNumeral() {
        val allDay = MetroAppointment("all-day", "Office closed",
            day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), true)
        val first = MetroAppointment("first", "Appointment", at(10), at(11), false)
        val second = MetroAppointment("second", "Meeting", at(13), at(14), false)
        val current = MetroAppointment("current", "In progress", at(6), at(9), false)
        assertNull(metroCalendarFace(metroUpcoming(listOf(current), at(8), zone)) { "unused" })
        assertEquals(MetroFace("10:00", "Appointment"), metroCalendarFace(listOf(first)) { "10:00" })
        assertEquals(MetroFace(first = "Office closed"), metroCalendarFace(metroUpcoming(listOf(allDay), at(20), zone)) { "unused" })
        val upcoming = metroUpcoming(listOf(second, first, allDay, current), at(8), zone)
        assertEquals(listOf(allDay, first, second), upcoming)
        assertEquals(MetroFace("10:00", "Appointment", "Meeting"), metroCalendarFace(upcoming) { "10:00" })
        assertEquals("Meeting at 13:00", metroCalendarFace(upcoming, { title, time -> "$title at $time" }) {
            if (it == first.start) "10:00" else "13:00"
        }?.second)
        assertTrue(metroUpcoming(listOf(allDay), at(1, day.plusDays(1)), zone).isEmpty())
    }

    @Test fun pluginAllDayUsesItsLocalTimestampRatherThanTheNativeUtcConvention() {
        val east = ZoneId.of("Asia/Tokyo")
        val start = day.atStartOfDay(east).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(east).toInstant().toEpochMilli()
        val event = MetroAppointment("plugin", "All day", start, end, allDay = true, utcAllDay = false)
        assertEquals(day, event.startDate(east))
        assertEquals(listOf(event), metroUpcoming(listOf(event), start + 100, east))
        assertTrue(metroUpcoming(listOf(event), end, east).isEmpty())
    }

    @Test fun dayStripStartsAtEightAndEndsAtSixUnlessEventsWidenIt() {
        assertEquals(MetroDayStrip(480, 1080, emptyList()), metroDayStrip(emptyList(), day, zone))
        val early = MetroAppointment("early", "Early event", at(7), at(9), false)
        val late = MetroAppointment("late", "Late event", at(17), at(20), false)
        val unrelated = MetroAppointment("yesterday", "Old event", at(2, day.minusDays(1)), at(3, day.minusDays(1)), false)
        val allDay = MetroAppointment("all-day", "All day", at(0), at(0, day.plusDays(1)), true)
        assertEquals(MetroDayStrip(420, 1200, listOf(420 to 540, 1020 to 1200)),
            metroDayStrip(listOf(early, late, unrelated, allDay), day, zone))
        val overnight = late.copy(end = at(3, day.plusDays(1)))
        assertEquals(1440, metroDayStrip(listOf(overnight), day, zone).endMinute)
    }

    @Test fun taskFaceCountsDueAndOverdueIncompleteTasksOnly() {
        val due = MetroDueTask("today", "Renew pass", day, false)
        val overdue = MetroDueTask("overdue", "Return books", day.minusDays(1), false)
        val completed = overdue.copy(key = "finished", completed = true)
        val future = due.copy(key = "future", due = day.plusDays(1))
        val undated = due.copy(key = "undated", due = null)
        assertNull(metroTasksFace(listOf(completed, future, undated), day, Int::toString))
        assertEquals(MetroFace("1", "Renew pass"), metroTasksFace(listOf(due), day, Int::toString))
        val ordered = metroTasks(listOf(undated, due, future, overdue, completed))
        assertEquals(listOf(overdue, due, future, undated), ordered)
        assertEquals(MetroFace("2", "Return books"), metroTasksFace(ordered, day, Int::toString))
    }

    @Test fun weatherRequiresRealCurrentDataAndScalesActualHours() {
        fun face(current: Double?, high: Double?) = metroWeatherFace(current, high, { "${it.toInt()}°" }, { "High of $it" })
        assertNull(face(null, 300.0))
        assertNull(face(Double.NaN, 300.0))
        assertEquals(MetroFace("290°"), face(290.0, null))
        assertEquals(MetroFace("290°", "High of 300°"), face(290.0, 300.0))
        assertEquals(emptyList<Float>(), metroHourBarFractions(emptyList()))
        assertEquals(listOf(0.5f), metroHourBarFractions(listOf(290.0)))
        assertEquals(listOf(0f, 1f, 0.5f), metroHourBarFractions(listOf(290.0, 300.0, 295.0)))
    }

    @Test fun musicLeavesEmptyMetadataAloneAndKeepsTheActualState() {
        assertNull(metroMusicFace(null, null, false, "Playing"))
        assertEquals(MetroFace(second = "Paused"), metroMusicFace(null, null, true, "Paused"))
        assertEquals(MetroFace(first = "Track", second = "Artist, Playing"), metroMusicFace("Track", "Artist", false, "Playing"))
    }

    @Test fun unfoldingClampsToSheetAndOnlyCoversFullyContainedTiles() {
        assertEquals(TileSlot(0, 0, 4, 4), metroUnfoldedSlot(TileSlot(3, 0, 1, 1), 8))
        val bottom = metroUnfoldedSlot(TileSlot(2, 7, 1, 1), 8)
        assertEquals(TileSlot(0, 4, 4, 4), bottom)
        assertEquals(TileSlot(0, 9, 4, 4), metroUnfoldedSlot(TileSlot(2, 10, 2, 2), 13))
        assertTrue(bottom.fullyCovers(TileSlot(2, 6, 2, 2)))
        assertFalse(bottom.fullyCovers(TileSlot(0, 3, 4, 2)))
        assertFalse(bottom.fullyCovers(TileSlot(0, 7, 2, 2)))
    }
}
