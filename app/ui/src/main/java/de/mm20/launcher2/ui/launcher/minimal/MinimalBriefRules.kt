package de.mm20.launcher2.ui.launcher.minimal

import java.time.LocalDateTime
import java.time.LocalTime

/** What tapping a bold part of the sentence opens. Mapped to real actions by the view model. */
sealed interface BriefTarget {
    data object None : BriefTarget
    data object Calendar : BriefTarget
    data object Weather : BriefTarget
    data object Alarm : BriefTarget
}

/** A weather icon: one of the `Forecast` icon ids. */
data class BriefIcon(val id: Int, val night: Boolean)

data class BriefSegment(
    val text: String,
    val bold: Boolean = false,
    val target: BriefTarget = BriefTarget.None,
    /** Drawn in place of [text], which is empty then. */
    val icon: BriefIcon? = null,
)

/** A timed, non-task event. All-day events and tasks are filtered out before this. */
data class BriefEvent(val title: String, val start: LocalDateTime, val end: LocalDateTime)

data class BriefTask(val title: String, val due: LocalDateTime)

data class BriefHour(
    val time: LocalDateTime,
    val wet: Boolean,
    val snow: Boolean,
    /** Highest temperature of the hour, in Kelvin. */
    val kelvin: Double,
    val icon: BriefIcon? = null,
    /** Already translated, e.g. "Partly cloudy". */
    val condition: String? = null,
)

data class BriefInput(
    /** The time being shown. */
    val at: LocalDateTime,
    val is24Hour: Boolean,
    val events: List<BriefEvent> = emptyList(),
    val calendarGranted: Boolean = false,
    val tasks: List<BriefTask> = emptyList(),
    val hours: List<BriefHour> = emptyList(),
    val fahrenheit: Boolean = false,
    val alarm: LocalDateTime? = null,
)

private const val MAX_TITLE = 32
private val words = listOf("", "", "two", "three", "four", "five", "six", "seven", "eight", "nine")

internal fun number(n: Int): String = words.getOrNull(n)?.takeIf { it.isNotEmpty() } ?: n.toString()

private fun String.sentence() = replaceFirstChar { it.uppercase() }

internal fun trimTitle(title: String): String =
    if (title.length > MAX_TITLE) title.take(MAX_TITLE - 1).trimEnd() + "…" else title

internal fun formatTime(time: LocalTime, is24Hour: Boolean): String {
    val minute = "%02d".format(time.minute)
    return if (is24Hour) "%02d:%s".format(time.hour, minute)
    else "${(time.hour + 11) % 12 + 1}:$minute"
}

private fun plain(text: String) = BriefSegment(text)
private fun bold(text: String, target: BriefTarget = BriefTarget.None) = BriefSegment(text, true, target)

/** The home sentence for [input]: up to three sources, most relevant first. Empty if there is nothing to say. */
fun buildBrief(input: BriefInput): List<BriefSegment> {
    val dayPart = DayPart.at(input.at.toLocalTime())
    val alarm = alarm(input, dayPart)
    // An alarm about to ring matters more than anything else
    val soon = input.alarm?.let { it <= input.at.plusHours(1) } == true
    val weather = weather(input)
    val sentences = listOfNotNull(
        alarm.takeIf { soon },
        calendar(input, dayPart),
        weather,
        tasks(input),
        alarm.takeUnless { soon },
        if (weather == null) currentWeather(input) else null, // nice to know, so only if there is room
    ).take(3)
    return sentences.flatMapIndexed { i, s -> if (i == 0) s else listOf(plain(" ")) + s }
}

private fun calendar(input: BriefInput, part: DayPart): List<BriefSegment>? {
    val at = input.at
    fun time(t: LocalDateTime) = formatTime(t.toLocalTime(), input.is24Hour)
    val today = input.events.filter { it.start.toLocalDate() == at.toLocalDate() }.sortedBy { it.start }
    // Events that end on another day would read as ending today.
    val running = input.events.filter { it.start <= at && it.end > at && it.end <= at.plusHours(12) }.minByOrNull { it.start }
    if (running != null) {
        return listOf(
            bold(trimTitle(running.title), BriefTarget.Calendar),
            plain(" runs until ${time(running.end)}."),
        )
    }
    val next = today.firstOrNull { it.start > at }
    if (next != null) {
        val first = today.first() === next && next.start.toLocalTime() < LocalTime.of(11, 0)
        return listOf(
            bold(trimTitle(next.title), BriefTarget.Calendar),
            plain(if (first) " is first, at ${time(next.start)}." else " is at ${time(next.start)}."),
        )
    }
    if (part == DayPart.Evening || part == DayPart.Night) {
        val tomorrow = input.events
            .filter { it.start.toLocalDate() == at.toLocalDate().plusDays(1) }
            .minByOrNull { it.start }
        return tomorrow?.let {
            listOf(plain("Tomorrow starts at "), bold(time(it.start), BriefTarget.Calendar), plain("."))
        }
    }
    if (input.calendarGranted && today.isNotEmpty()) {
        return listOf(plain("Nothing else is on your "), bold("calendar", BriefTarget.Calendar), plain(" today."))
    }
    return null
}

private fun iconOf(hour: BriefHour?): List<BriefSegment> =
    if (hour?.icon == null) emptyList() else listOf(BriefSegment("", icon = hour.icon))

private fun degrees(kelvin: Double, fahrenheit: Boolean): String =
    "${Math.round(if (fahrenheit) kelvin * 9 / 5 - 459.67 else kelvin - 273.15)}°"

/** Some providers only forecast every six hours; anything older is stale. */
private fun hourAt(input: BriefInput): BriefHour? =
    input.hours.filter { it.time <= input.at && it.time > input.at.minusHours(6) }.maxByOrNull { it.time }

private fun currentWeather(input: BriefInput): List<BriefSegment>? {
    val hour = hourAt(input) ?: return null
    val condition = hour.condition?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.lowercase() }
    return iconOf(hour) + bold(degrees(hour.kelvin, input.fahrenheit), BriefTarget.Weather) +
            plain(if (condition != null) ", $condition." else " outside.")
}

/** Rain or snow on the way, else the high of the day while it is still to come. */
private fun weather(input: BriefInput): List<BriefSegment>? {
    val at = input.at
    fun time(t: LocalDateTime) = formatTime(t.toLocalTime(), input.is24Hour)
    val hours = input.hours.sortedBy { it.time }
    val current = hourAt(input)
    if (current != null && current.wet) {
        val end = hours.firstOrNull { it.time > at && !it.wet }
        if (end != null) {
            val word = if (current.snow) "Snow" else "Rain"
            return iconOf(current) + listOf(plain("$word until "), bold(time(end.time), BriefTarget.Weather), plain("."))
        }
    } else {
        val wet = hours.firstOrNull { it.time > at && it.time <= at.plusHours(12) && it.wet }
        if (wet != null) {
            val word = if (wet.snow) "Snow" else "Rain"
            return iconOf(wet) + listOf(plain("$word from "), bold(time(wet.time), BriefTarget.Weather), plain("."))
        }
    }
    if (at.toLocalTime() < LocalTime.of(15, 0)) {
        val high = hours.filter { it.time.toLocalDate() == at.toLocalDate() }.maxOfOrNull { it.kelvin }
        if (high != null) {
            return iconOf(current) + listOf(
                plain("A high of "),
                bold(degrees(high, input.fahrenheit), BriefTarget.Weather),
                plain(" today."),
            )
        }
    }
    return null
}

private fun tasks(input: BriefInput): List<BriefSegment>? {
    val due = input.tasks.filter { it.due.toLocalDate() == input.at.toLocalDate() }
    return when (due.size) {
        0 -> null
        1 -> listOf(bold(trimTitle(due[0].title), BriefTarget.Calendar), plain(" is due today."))
        else -> listOf(bold("${number(due.size)} tasks".sentence(), BriefTarget.Calendar), plain(" are due today."))
    }
}

private fun alarm(input: BriefInput, part: DayPart): List<BriefSegment>? {
    val alarm = input.alarm ?: return null
    // Within 8 hours, like Kvaesitso's clock widget. From the evening on also the one for tomorrow.
    val hours = if (part == DayPart.Evening || part == DayPart.Night) 24L else 8L
    if (alarm <= input.at || alarm > input.at.plusHours(hours)) return null
    return listOf(
        plain("Your alarm is set for "),
        bold(formatTime(alarm.toLocalTime(), input.is24Hour), BriefTarget.Alarm),
        plain("."),
    )
}
