package de.mm20.launcher2.ui.launcher.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class BriefRulesTest {
    private val day = LocalDate.of(2026, 12, 11)

    private fun t(h: Int, m: Int = 0, plusDays: Long = 0) = day.plusDays(plusDays).atTime(h, m)

    private fun input(
        at: LocalDateTime,
        is24Hour: Boolean = false,
        block: (BriefInput) -> BriefInput = { it },
    ) = block(BriefInput(at = at, is24Hour = is24Hour))

    private fun render(input: BriefInput, strings: BriefStrings = English) =
        buildBrief(input, strings).joinToString("") { if (it.bold) "[${it.text}]" else it.text }

    private fun event(title: String, start: LocalDateTime, end: LocalDateTime = start.plusHours(1)) =
        BriefEvent(title, start, end)

    @Test
    fun emptyWithNothingToSay() {
        assertEquals("", render(input(t(10))))
    }

    @Test
    fun nextEventAndFirstEvent() {
        val standup = event("Standup", t(9, 30))
        assertEquals(
            "[Standup] is first, at 9:30 am.",
            render(input(t(8)) { it.copy(events = listOf(standup)) }),
        )
        assertEquals(
            "[Lunch] is at 12:15 pm.",
            render(input(t(11)) { it.copy(events = listOf(standup, event("Lunch", t(12, 15)))) }),
        )
        assertEquals(
            "[Review] is at 11:00 am.",
            render(input(t(7)) { it.copy(events = listOf(event("Review", t(11)))) }),
        )
    }

    @Test
    fun runningEvent() {
        val e = event("Design review", t(15), t(16))
        assertEquals("[Design review] runs until 4:00 pm.", render(input(t(15, 20)) { it.copy(events = listOf(e)) }))
    }

    @Test
    fun tomorrowOnlyInEveningAndNight() {
        val tomorrow = event("Planning", t(10, 0, 1))
        assertEquals(
            "Tomorrow starts at [10:00 am].",
            render(input(t(19)) { it.copy(events = listOf(tomorrow)) }),
        )
        assertEquals("", render(input(t(13)) { it.copy(events = listOf(tomorrow)) }))
    }

    @Test
    fun nothingElseNeedsPermissionAndAnEarlierEvent() {
        val earlier = event("Standup", t(9, 30))
        assertEquals(
            "Nothing else is on your [calendar] today.",
            render(input(t(13)) { it.copy(events = listOf(earlier), calendarGranted = true) }),
        )
        assertEquals("", render(input(t(13)) { it.copy(events = listOf(earlier)) }))
        assertEquals("", render(input(t(13)) { it.copy(calendarGranted = true) }))
    }

    @Test
    fun weatherRainFromUntilAndHigh() {
        fun hour(h: Int, wet: Boolean, kelvin: Double = 294.0) = BriefHour(t(h), wet, false, kelvin)
        val coming = listOf(hour(9, false), hour(12, false), hour(16, true))
        assertEquals("Rain from [4:00 pm].", render(input(t(10)) { it.copy(hours = coming) }))
        val wetNow = listOf(hour(9, true), hour(12, true), hour(18, false))
        assertEquals("Rain until [6:00 pm].", render(input(t(10)) { it.copy(hours = wetNow) }))
        val dry = listOf(hour(9, false, 294.15), hour(12, false, 295.0))
        assertEquals("A high of [22°] today.", render(input(t(10)) { it.copy(hours = dry) }))
        assertEquals("A high of [71°] today.", render(input(t(10)) { it.copy(hours = dry, fahrenheit = true) }))
        assertEquals("[22°] outside.", render(input(t(16)) { it.copy(hours = dry) }))
        assertEquals("", render(input(t(19)) { it.copy(hours = dry) }))
        val snow = listOf(BriefHour(t(9), false, false, 270.0), BriefHour(t(14), true, true, 270.0))
        assertEquals("Snow from [2:00 pm].", render(input(t(10)) { it.copy(hours = snow) }))
    }

    @Test
    fun currentWeatherComesLastWithItsIcon() {
        val clear = BriefIcon(0, night = false)
        val rain = BriefIcon(12, night = false)
        val hours = listOf(
            BriefHour(t(15), false, false, 294.15, clear, "Clear sky"),
            BriefHour(t(20), true, false, 290.0, rain, "Rain"),
        )
        val dry = input(t(16)) { it.copy(hours = hours.take(1), tasks = listOf(BriefTask("Book dentist", t(17)))) }
        assertEquals("[Book dentist] is due today. [21°], clear sky.", render(dry))
        assertEquals(listOf(clear), buildBrief(dry, English).mapNotNull { it.icon })
        // The icon goes with what the sentence is about
        val wet = input(t(16)) { it.copy(hours = hours) }
        assertEquals("Rain from [8:00 pm].", render(wet))
        assertEquals(rain, buildBrief(wet, English).first().icon)
    }

    @Test
    fun glanceHasTheAlarmAndTheWeatherNow() {
        val cloudy = BriefIcon(5, night = false)
        val now = BriefHour(t(10), false, false, 294.15, cloudy, "Partly cloudy")
        val i = input(t(10)) { it.copy(hours = listOf(now), alarm = t(17)) }
        assertEquals(Glance("5:00 pm", GlanceWeather("21°", "Partly cloudy", cloudy)), buildGlance(i, English))
        // Rain on the way matters more than the condition, but the icon stays that of now
        val rain = i.copy(hours = i.hours + BriefHour(t(16), true, false, 290.0, BriefIcon(12, false), "Rain"))
        assertEquals(GlanceWeather("21°", "Rain from 4:00 pm", cloudy), buildGlance(rain, English).weather)
        // Too far off, and too old
        val later = input(t(18)) { it.copy(hours = listOf(now), alarm = t(19, 0, 1)) }
        assertEquals(Glance(), buildGlance(later, English))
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
            "",
            render(input(t(10)) { it.copy(tasks = listOf(BriefTask("Later", t(10, 0, 1)))) }),
        )
    }

    @Test
    fun alarmWithinEightHoursOrADayFromTheEvening() {
        val alarm = t(7, 30, 1)
        assertEquals("Your alarm is set for [7:30 am].", render(input(t(22)) { it.copy(alarm = alarm) }))
        assertEquals("", render(input(t(13)) { it.copy(alarm = alarm) }))
        assertEquals("", render(input(t(22)) { it.copy(alarm = t(23, 0, 2)) }))
    }

    @Test
    fun alarmByDayAndFirstWhenSoon() {
        assertEquals("Your alarm is set for [5:00 pm].", render(input(t(13)) { it.copy(alarm = t(17)) }))
        assertEquals("", render(input(t(8)) { it.copy(alarm = t(17)) }))
        assertEquals("", render(input(t(13)) { it.copy(alarm = t(12, 59)) }))
        val lunch = listOf(event("Lunch", t(13, 30)))
        assertEquals(
            "Your alarm is set for [1:00 pm]. [Lunch] is at 1:30 pm.",
            render(input(t(12, 10)) { it.copy(events = lunch, alarm = t(13)) }),
        )
        assertEquals(
            "[Lunch] is at 1:30 pm. Your alarm is set for [1:00 pm].",
            render(input(t(11, 30)) { it.copy(events = lunch, alarm = t(13)) }),
        )
    }

    @Test
    fun keepsTopThreeInPriorityOrder() {
        val i = input(t(8)) {
            it.copy(
                events = listOf(event("Standup", t(9, 30))),
                alarm = t(15),
                hours = listOf(BriefHour(t(8), false, false, 294.15)),
                tasks = listOf(BriefTask("Book dentist", t(17))),
            )
        }
        assertEquals("[Standup] is first, at 9:30 am. A high of [21°] today. [Book dentist] is due today.", render(i))
    }

    @Test
    fun timeFormatAndTitleTrimming() {
        assertEquals("09:30", English.time(LocalTime.of(9, 30), true))
        assertEquals("12:05 am", English.time(LocalTime.of(0, 5), false))
        assertEquals("1:00 pm", English.time(LocalTime.of(13, 0), false))
        val long = "x".repeat(40)
        assertEquals(32, trimTitle(long).length)
        assertTrue(trimTitle(long).endsWith("…"))
        assertEquals("short", trimTitle("short"))
        assertEquals(
            "[Lunch] is at 12:15.",
            render(input(t(8), is24Hour = true) { it.copy(events = listOf(event("Lunch", t(12, 15)))) }),
        )
    }

    @Test
    fun amAndPmInTheSentence() {
        val e = listOf(event("Brunch", t(10, 30)), event("Dinner", t(19, 0)))
        assertEquals("[Brunch] is first, at 10:30 am.", render(input(t(8)) { it.copy(events = e) }))
        assertEquals("[Dinner] is at 7:00 pm.", render(input(t(12)) { it.copy(events = e) }))
    }

    @Test
    fun templatesMayReorderPlaceholders() {
        val reordered = object : BriefStrings by English {
            override fun template(text: BriefText) =
                if (text == BriefText.IsAt) "At %2\$s: %1\$s (100%%)" else English.template(text)
        }
        val e = listOf(event("Lunch", t(12, 15)))
        assertEquals("At 12:15 pm: [Lunch] (100%)", render(input(t(11)) { it.copy(events = e) }, reordered))
        val segments = buildBrief(input(t(11)) { it.copy(events = e) }, reordered)
        val title = segments.single { it.bold }
        assertEquals("Lunch", title.text)
        assertEquals(BriefTarget.Calendar, title.target)
    }

    @Test
    fun titlesWithPlaceholdersComeThroughUnharmed() {
        val title = "Pay %1\$s 50% %2\$s %%"
        val e = listOf(event(title, t(12, 15)))
        assertEquals("[$title] is at 12:15 pm.", render(input(t(11)) { it.copy(events = e) }))
        val tasks = listOf(BriefTask("Buy %1\$s", t(17)))
        assertEquals("[Buy %1\$s] is due today.", render(input(t(10)) { it.copy(tasks = tasks) }))
    }

    @Test
    fun missingArgumentsAreSkipped() {
        assertEquals(listOf("a  b"), fill("a %3\$s b", listOf(BriefArg("x"))).map { it.text })
    }
}

/** Plain English, as in strings.xml. */
private object English : BriefStrings {
    override fun template(text: BriefText) = when (text) {
        BriefText.CalendarWord -> "calendar"
        BriefText.RunsUntil -> "%1\$s runs until %2\$s."
        BriefText.IsFirstAt -> "%1\$s is first, at %2\$s."
        BriefText.IsAt -> "%1\$s is at %2\$s."
        BriefText.TomorrowStartsAt -> "Tomorrow starts at %1\$s."
        BriefText.NothingElse -> "Nothing else is on your %1\$s today."
        BriefText.RainUntil -> "Rain until %1\$s."
        BriefText.SnowUntil -> "Snow until %1\$s."
        BriefText.RainFrom -> "Rain from %1\$s."
        BriefText.SnowFrom -> "Snow from %1\$s."
        BriefText.HighToday -> "A high of %1\$s today."
        BriefText.Outside -> "%1\$s outside."
        BriefText.OutsideWithCondition -> "%1\$s, %2\$s."
        BriefText.AlarmSet -> "Your alarm is set for %1\$s."
    }

    override fun dueToday(count: Int) = if (count == 1) "%1\$s is due today." else "%1\$s are due today."

    private val words = listOf("two", "three", "four", "five", "six", "seven", "eight", "nine")

    override fun tasks(count: Int) =
        "${words.getOrNull(count - 2) ?: count} tasks".replaceFirstChar { it.uppercase() }

    override fun time(time: LocalTime, is24Hour: Boolean): String {
        val minute = "%02d".format(time.minute)
        if (is24Hour) return "%02d:%s".format(time.hour, minute)
        return "${(time.hour + 11) % 12 + 1}:$minute ${if (time.hour < 12) "am" else "pm"}"
    }
}
