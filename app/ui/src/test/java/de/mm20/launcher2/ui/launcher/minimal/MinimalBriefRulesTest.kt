package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MinimalBriefRulesTest {
    private val day = LocalDate.of(2026, 12, 11)

    private fun t(h: Int, m: Int = 0, plusDays: Long = 0) = day.plusDays(plusDays).atTime(h, m)

    private fun input(
        at: LocalDateTime,
        now: LocalDateTime = at,
        is24Hour: Boolean = false,
        block: (BriefInput) -> BriefInput = { it },
    ) = block(BriefInput(at = at, now = now, is24Hour = is24Hour, dateText = "Friday 11 December"))

    private fun render(input: BriefInput) =
        buildBrief(input).joinToString("") { if (it.bold) "[${it.text}]" else it.text }

    private fun event(title: String, start: LocalDateTime, end: LocalDateTime = start.plusHours(1)) =
        BriefEvent(title, start, end)

    @Test
    fun fallsBackToTheDate() {
        assertEquals("Friday 11 December.", render(input(t(10))))
    }

    @Test
    fun nextEventAndFirstEvent() {
        val standup = event("Standup", t(9, 30))
        assertEquals(
            "[Standup] is first, at 9:30.",
            render(input(t(8)) { it.copy(events = listOf(standup)) }),
        )
        assertEquals(
            "[Lunch] is at 12:15.",
            render(input(t(11)) { it.copy(events = listOf(standup, event("Lunch", t(12, 15)))) }),
        )
        assertEquals(
            "[Review] is at 11:00.",
            render(input(t(7)) { it.copy(events = listOf(event("Review", t(11)))) }),
        )
    }

    @Test
    fun runningEvent() {
        val e = event("Design review", t(15), t(16))
        assertEquals("[Design review] runs until 4:00.", render(input(t(15, 20)) { it.copy(events = listOf(e)) }))
    }

    @Test
    fun tomorrowOnlyInEveningAndNight() {
        val tomorrow = event("Planning", t(10, 0, 1))
        assertEquals(
            "Tomorrow starts at [10:00].",
            render(input(t(19)) { it.copy(events = listOf(tomorrow)) }),
        )
        assertEquals("Friday 11 December.", render(input(t(13)) { it.copy(events = listOf(tomorrow)) }))
    }

    @Test
    fun nothingElseNeedsPermissionAndAnEarlierEvent() {
        val earlier = event("Standup", t(9, 30))
        assertEquals(
            "Nothing else is on your [calendar] today.",
            render(input(t(13)) { it.copy(events = listOf(earlier), calendarGranted = true) }),
        )
        assertEquals("Friday 11 December.", render(input(t(13)) { it.copy(events = listOf(earlier)) }))
        assertEquals("Friday 11 December.", render(input(t(13)) { it.copy(calendarGranted = true) }))
    }

    @Test
    fun peopleNeverShowContentAndCountSenders() {
        val one = listOf(BriefMessage("a", "Sam"))
        assertEquals("[Sam] sent a message.", render(input(t(10)) { it.copy(messages = one) }))
        val two = one + BriefMessage("b", "Alex") + BriefMessage("c", "Sam")
        assertEquals("[Sam] and [Alex] sent messages.", render(input(t(10)) { it.copy(messages = two) }))
        val many = two + BriefMessage("d", "Kim")
        val segments = buildBrief(input(t(10)) { it.copy(messages = many) })
        assertEquals("Three people sent messages.", segments.joinToString("") { it.text })
        assertTrue(segments.first { it.bold }.target == BriefTarget.None)
        assertEquals(BriefTarget.Notification("a"), buildBrief(input(t(10)) { it.copy(messages = one) }).first().target)
    }

    @Test
    fun peopleAndMusicStaySilentWhenLookingAhead() {
        val now = t(10)
        val at = t(10, 30)
        val i = input(at, now) {
            it.copy(
                messages = listOf(BriefMessage("a", "Sam")),
                music = BriefMusic("Night Drive", playing = false),
            )
        }
        assertEquals("Friday 11 December.", render(i))
        val within = input(t(10, 9), now) { it.copy(messages = listOf(BriefMessage("a", "Sam"))) }
        assertEquals("[Sam] sent a message.", render(within))
    }

    @Test
    fun weatherRainFromUntilAndHigh() {
        fun hour(h: Int, wet: Boolean, kelvin: Double = 294.0) = BriefHour(t(h), wet, false, kelvin)
        val coming = listOf(hour(9, false), hour(12, false), hour(16, true))
        assertEquals("Rain from [4:00].", render(input(t(10)) { it.copy(hours = coming) }))
        val wetNow = listOf(hour(9, true), hour(12, true), hour(18, false))
        assertEquals("Rain until [6:00].", render(input(t(10)) { it.copy(hours = wetNow) }))
        val dry = listOf(hour(9, false, 294.15), hour(12, false, 295.0))
        assertEquals("A high of [22°] today.", render(input(t(10)) { it.copy(hours = dry) }))
        assertEquals("A high of [71°] today.", render(input(t(10)) { it.copy(hours = dry, fahrenheit = true) }))
        assertEquals("Friday 11 December.", render(input(t(16)) { it.copy(hours = dry) }))
        val snow = listOf(BriefHour(t(9), false, false, 270.0), BriefHour(t(14), true, true, 270.0))
        assertEquals("Snow from [2:00].", render(input(t(10)) { it.copy(hours = snow) }))
    }

    @Test
    fun tasksUseWordsForSmallNumbers() {
        val one = listOf(BriefTask("Book dentist", t(17)))
        assertEquals("[Book dentist] is due today.", render(input(t(10)) { it.copy(tasks = one) }))
        val two = one + BriefTask("Pay rent", t(12))
        assertEquals("[Two tasks] are due today.", render(input(t(10)) { it.copy(tasks = two) }))
        val ten = List(10) { BriefTask("T$it", t(12)) }
        assertEquals("[10 tasks] are due today.", render(input(t(10)) { it.copy(tasks = ten) }))
        assertEquals(
            "Friday 11 December.",
            render(input(t(10)) { it.copy(tasks = listOf(BriefTask("Later", t(10, 0, 1)))) }),
        )
    }

    @Test
    fun alarmOnlyAtNightWithinADay() {
        val alarm = t(7, 30, 1)
        assertEquals("Your alarm is set for [7:30].", render(input(t(22)) { it.copy(alarm = alarm) }))
        assertEquals("Friday 11 December.", render(input(t(13)) { it.copy(alarm = alarm) }))
        assertEquals("Friday 11 December.", render(input(t(22)) { it.copy(alarm = t(23, 0, 2)) }))
    }

    @Test
    fun musicPausedOrPlaying() {
        assertEquals(
            "[Night Drive] is paused.",
            render(input(t(10)) { it.copy(music = BriefMusic("Night Drive", false)) }),
        )
        val playing = buildBrief(input(t(10)) { it.copy(music = BriefMusic("Night Drive", true)) })
        assertEquals(BriefTarget.MusicOpen, playing.first().target)
    }

    @Test
    fun keepsTopThreeInPriorityOrder() {
        val i = input(t(8)) {
            it.copy(
                events = listOf(event("Standup", t(9, 30))),
                messages = listOf(BriefMessage("a", "Sam")),
                hours = listOf(BriefHour(t(8), false, false, 294.15)),
                tasks = listOf(BriefTask("Book dentist", t(17))),
            )
        }
        assertEquals("[Standup] is first, at 9:30. [Sam] sent a message. A high of [21°] today.", render(i))
    }

    @Test
    fun timeFormatAndTitleTrimming() {
        assertEquals("09:30", formatTime(t(9, 30).toLocalTime(), true))
        assertEquals("12:05", formatTime(t(0, 5).toLocalTime(), false))
        assertEquals("1:00", formatTime(t(13).toLocalTime(), false))
        val long = "x".repeat(40)
        assertEquals(32, trimTitle(long).length)
        assertTrue(trimTitle(long).endsWith("…"))
        assertEquals("short", trimTitle("short"))
        assertEquals(
            "[Lunch] is at 12:15.",
            render(input(t(8), is24Hour = true) { it.copy(events = listOf(event("Lunch", t(12, 15)))) }),
        )
    }
}
