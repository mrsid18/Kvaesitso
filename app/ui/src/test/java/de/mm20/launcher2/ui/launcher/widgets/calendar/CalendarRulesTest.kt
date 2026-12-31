package de.mm20.launcher2.ui.launcher.widgets.calendar

import de.mm20.launcher2.widgets.CalendarWidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class CalendarRulesTest {
    private val friday = LocalDate.of(2026, 12, 11)

    private object Strings : EventStrings {
        override val allDay = "All day"
        override fun until(time: String) = "to $time"
        override fun shortTime(time: LocalTime) = "$time"
    }

    private fun event(title: String, start: LocalDateTime, end: LocalDateTime = start.plusHours(1), allDay: Boolean = false) =
        PlanEvent(title, title, start, end, allDay)

    private fun todo(title: String, due: LocalDate, done: Boolean = false) = PlanTodo(title, title, due, done)

    @Test
    fun weekStartsTodayAndSortsByTime() {
        val week = planWeek(
            friday,
            listOf(
                event("Review", friday.atTime(15, 0)),
                event("Holiday", friday.atStartOfDay(), friday.plusDays(1).atStartOfDay().minusNanos(1), allDay = true),
                event("Standup", friday.atTime(9, 30)),
                event("Next week", friday.plusDays(7).atTime(9, 0)),
            ),
            listOf(todo("Invoice", friday.plusDays(3)), todo("Late", friday.minusDays(1))),
        )
        assertEquals(7, week.size)
        assertEquals(friday, week[0].date)
        assertEquals(listOf("Holiday", "Standup", "Review"), week[0].events.map { it.title })
        assertEquals(listOf("Invoice"), week[3].todos.map { it.title })
        assertEquals(1, week.sumOf { it.todos.size })
        assertEquals(3, week.sumOf { it.events.size })
    }

    @Test
    fun eventsOverMidnightAreOnBothDays() {
        val night = event("Night train", friday.atTime(22, 0), friday.plusDays(1).atTime(6, 0))
        val party = event("Party", friday.atTime(20, 0), friday.plusDays(1).atStartOfDay())
        val week = planWeek(friday, listOf(night, party), emptyList())
        assertEquals(listOf("Party", "Night train"), week[0].events.map { it.title })
        assertEquals(listOf("Night train"), week[1].events.map { it.title })
        assertEquals("22:00", eventLabel(night, friday, Strings))
        assertEquals("to 06:00", eventLabel(night, friday.plusDays(1), Strings))
    }

    @Test
    fun theMiddleOfALongEventIsAllDay() {
        val trip = event("Trip", friday.atTime(8, 0), friday.plusDays(2).atTime(18, 0))
        assertEquals("All day", eventLabel(trip, friday.plusDays(1), Strings))
    }

    @Test
    fun aDayThatIsGoneFallsBackToToday() {
        assertEquals(friday, pickedDay(null, friday))
        assertEquals(friday.plusDays(6), pickedDay(friday.plusDays(6), friday))
        assertEquals(friday, pickedDay(friday.minusDays(1), friday))
        assertEquals(friday, pickedDay(friday.plusDays(7), friday))
    }

    @Test
    fun theDayUnderTheFinger() {
        assertEquals(0, dayAt(0f, 700, rtl = false))
        assertEquals(2, dayAt(250f, 700, rtl = false))
        assertEquals(4, dayAt(250f, 700, rtl = true))
        // Also beyond the ends, where a drag can go
        assertEquals(0, dayAt(-50f, 700, rtl = false))
        assertEquals(6, dayAt(700f, 700, rtl = false))
        assertEquals(0, dayAt(900f, 700, rtl = true))
        assertEquals(6, dayAt(-50f, 700, rtl = true))
    }

    @Test
    @Suppress("DEPRECATION")
    fun excludedCalendarsAlsoFromOldSettings() {
        assertEquals(emptyList<String>(), excludedCalendars(CalendarWidgetConfig()))
        assertEquals(listOf("local:3"), excludedCalendars(CalendarWidgetConfig(legacyExcludedCalendarIds = listOf(3L))))
        val both = CalendarWidgetConfig(legacyExcludedCalendarIds = listOf(3L), excludedCalendarIds = listOf("tasks.org:1"))
        assertEquals(listOf("tasks.org:1"), excludedCalendars(both))
    }

    @Test
    fun hiddenAndCompletedItemsAreLeftOut() {
        val all = CalendarWidgetConfig()
        val open = CalendarWidgetConfig(completedTasks = false)
        assertTrue(isShown("a", completed = true, all, emptySet()))
        assertFalse(isShown("a", completed = true, open, emptySet()))
        assertTrue(isShown("a", completed = false, open, emptySet()))
        assertFalse(isShown("a", completed = false, all, setOf("a")))
    }
}
