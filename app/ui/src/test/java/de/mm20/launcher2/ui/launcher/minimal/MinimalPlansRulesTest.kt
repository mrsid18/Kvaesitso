package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

class MinimalPlansRulesTest {
    private val friday = LocalDate.of(2026, 12, 11)

    private object Strings : PlansStrings {
        override val today = "Today"
        override val allDay = "All day"
        override val has = "%1\$s has %2\$s."
        override val hasBoth = "%1\$s has %2\$s and %3\$s."
        override val clear = "%1\$s is clear."
        override val isFirst = "%1\$s is first, at %2\$s."
        override val isNext = "%1\$s is next, at %2\$s."
        override val isAt = "%1\$s is at %2\$s."
        override val jotted = "You jotted %1\$s today."
        override val jottedNone = "Nothing yet."
        override fun until(time: String) = "to $time"
        override fun weekday(date: LocalDate) = date.dayOfWeek.name
        override fun time(time: LocalTime) = "$time am"
        override fun shortTime(time: LocalTime) = "$time"
        override fun events(count: Int) = "$count events"
        override fun todos(count: Int) = "$count to-dos"
        override fun notes(count: Int) = "$count notes"
    }

    private fun event(title: String, start: LocalDateTime, end: LocalDateTime = start.plusHours(1), allDay: Boolean = false) =
        PlanEvent(title, title, start, end, allDay)

    private fun todo(title: String, due: LocalDate, done: Boolean = false) = PlanTodo(title, title, due, done)

    private fun text(brief: PlanBrief) = brief.parts.joinToString("") { it.text }

    // ---- Week ----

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

    // ---- Sentence ----

    @Test
    fun sentenceNamesTheFirstEvent() {
        val day = PlanDay(
            friday,
            listOf(event("Standup", friday.atTime(9, 30)), event("Lunch", friday.atTime(12, 30))),
            listOf(todo("Dentist", friday), todo("Plants", friday), todo("Done", friday, done = true)),
        )
        val brief = weekBrief(day, friday.atTime(8, 0), Strings)
        assertEquals("Today has 2 events and 2 to-dos. Standup is first, at 09:30 am.", text(brief))
        assertEquals("Standup", brief.event?.title)
        assertEquals(
            listOf(PlanTap.Calendar, PlanTap.Todos, PlanTap.Event),
            brief.parts.mapNotNull { it.tap },
        )
        assertEquals("Today has 2 events and 2 to-dos. Lunch is next, at 12:30 am.", text(weekBrief(day, friday.atTime(10, 0), Strings)))
        assertEquals("Today has 2 events and 2 to-dos.", text(weekBrief(day, friday.atTime(13, 0), Strings)))
    }

    @Test
    fun otherDaysGoByTheirName() {
        val monday = friday.plusDays(3)
        val now = friday.atTime(20, 0)
        val one = PlanDay(monday, listOf(event("Dentist", monday.atTime(11, 0))), emptyList())
        assertEquals("MONDAY has 1 events. Dentist is at 11:00 am.", text(weekBrief(one, now, Strings)))
        assertEquals("MONDAY has 1 to-dos.", text(weekBrief(PlanDay(monday, emptyList(), listOf(todo("A", monday))), now, Strings)))
        assertEquals("MONDAY is clear.", text(weekBrief(PlanDay(monday, emptyList(), listOf(todo("A", monday, true))), now, Strings)))
    }

    @Test
    fun allDayEventsHaveNoTimeInTheSentence() {
        val day = PlanDay(friday, listOf(event("Holiday", friday.atStartOfDay(), allDay = true)), emptyList())
        val brief = weekBrief(day, friday.minusDays(1).atTime(9, 0), Strings)
        assertEquals("FRIDAY has 1 events.", text(brief))
        assertNull(brief.event)
    }

    @Test
    fun notesAreCounted() {
        assertEquals("Nothing yet.", text(notesBrief(0, Strings)))
        assertEquals("You jotted 3 notes today.", text(notesBrief(3, Strings)))
    }

    // ---- Draft ----

    private val english = dayWords(friday, Locale.US, "today", "tomorrow")
    private fun parse(text: String) = parseDraft(text, english, Locale.US)

    @Test
    fun plainTextIsANote() {
        val draft = parse("gate code is on the fridge ")
        assertFalse(draft.isTodo)
        assertNull(draft.day)
        assertEquals("Gate code is on the fridge", draft.note)
    }

    @Test
    fun aDayAtTheEndMakesATodo() {
        val draft = parse("call the bank Mon")
        assertTrue(draft.isTodo)
        assertEquals("Call the bank", draft.todo)
        assertEquals(3, draft.day)
        // Still the whole text if it is saved as a note after all
        assertEquals("Call the bank Mon", draft.note)
        assertEquals(0, parse("pay rent friday").day)
        assertEquals(1, parse("pay rent tomorrow").day)
        assertEquals(6, parse("pay rent thurs").day)
    }

    @Test
    fun aDashMakesATodo() {
        val draft = parse("- send invoice")
        assertTrue(draft.isTodo)
        assertNull(draft.day)
        assertEquals("Send invoice", draft.todo)
    }

    @Test
    fun aDayAloneIsText() {
        val draft = parse("sunday")
        assertFalse(draft.isTodo)
        assertEquals("Sunday", draft.todo)
        assertEquals("", parse("  - ").todo)
    }

    @Test
    fun daysWorkInTheLanguageOfTheDevice() {
        val german = dayWords(friday, Locale.GERMANY, "heute", "morgen")
        assertEquals(3, parseDraft("Bank anrufen Montag", german, Locale.GERMANY).day)
        assertEquals(1, parseDraft("Bank anrufen morgen", german, Locale.GERMANY).day)
        assertNull(parseDraft("Es ist so", german, Locale.GERMANY).day)
    }

    // ---- Daily note ----

    @Test
    fun jotsSurviveWritingAndReading() {
        val jot = Jot(LocalTime.of(9, 5), "Robin likes The Overstory")
        assertEquals("- 09:05 Robin likes The Overstory", jotLine(jot))
        assertEquals(listOf(jot), readJots("# Friday\n\nSome text\n- a list item\n${jotLine(jot)}\n- 27:10 no time\n- [ ] 9:00 task"))
    }

    @Test
    fun readsWindowsLineEnds() {
        assertEquals(listOf(Jot(LocalTime.of(9, 5), "A"), Jot(LocalTime.of(10, 0), "B")), readJots("- 9:05 A\r\n* 10:00 B\r\n"))
    }

    @Test
    fun noteNamesFollowMomentFormats() {
        val at = LocalDateTime.of(2026, 1, 2, 15, 4)
        fun format(f: String) = momentFormat(f, at, Locale.US)
        assertEquals("2026-01-02", format("YYYY-MM-DD"))
        assertEquals("2026/01-January/2026-01-02-Friday", format("YYYY/MM-MMMM/YYYY-MM-DD-dddd"))
        assertEquals("Daily 2nd Jan 26", format("[Daily] Do MMM YY"))
        assertEquals("2026-W01", format("GGGG-[W]WW"))
        assertEquals("3:04 pm", format("h:mm a"))
    }

    @Test
    fun templatesAreFilled() {
        val at = LocalDateTime.of(2026, 1, 2, 15, 4)
        assertEquals(
            "# 2026-01-02\nFriday 2026-01-02 15:04 {{other}} \$1",
            fillNoteTemplate("# {{title}}\n{{date:dddd}} {{date}} {{time}} {{other}} \$1", "2026-01-02", at, Locale.US),
        )
    }
}
