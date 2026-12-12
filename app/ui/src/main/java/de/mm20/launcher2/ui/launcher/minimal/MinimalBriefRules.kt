package de.mm20.launcher2.ui.launcher.minimal

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/** What tapping a bold part of the sentence opens. Mapped to real actions by the view model. */
sealed interface BriefTarget {
    data object None : BriefTarget
    data object Calendar : BriefTarget
    data object Weather : BriefTarget
    data object Alarm : BriefTarget
    data object MusicResume : BriefTarget
    data object MusicOpen : BriefTarget
    data class Notification(val key: String) : BriefTarget
}

data class BriefSegment(
    val text: String,
    val bold: Boolean = false,
    val target: BriefTarget = BriefTarget.None,
)

/** A timed, non-task event. All-day events and tasks are filtered out before this. */
data class BriefEvent(val title: String, val start: LocalDateTime, val end: LocalDateTime)

data class BriefTask(val title: String, val due: LocalDateTime)

/** One conversation with an unread message. Never carries message content. */
data class BriefMessage(val key: String, val sender: String)

data class BriefHour(
    val time: LocalDateTime,
    val wet: Boolean,
    val snow: Boolean,
    /** Highest temperature of the hour, in Kelvin. */
    val kelvin: Double,
)

data class BriefMusic(val title: String, val playing: Boolean)

data class BriefInput(
    /** The time being shown. */
    val at: LocalDateTime,
    val now: LocalDateTime,
    val is24Hour: Boolean,
    /** Already formatted for the locale, e.g. "Friday 11 December". */
    val dateText: String,
    val events: List<BriefEvent> = emptyList(),
    val calendarGranted: Boolean = false,
    val tasks: List<BriefTask> = emptyList(),
    val messages: List<BriefMessage> = emptyList(),
    val hours: List<BriefHour> = emptyList(),
    val fahrenheit: Boolean = false,
    val alarm: LocalDateTime? = null,
    val music: BriefMusic? = null,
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

/** The home sentence for [input]: up to three sources, most relevant first, else the date. */
fun buildBrief(input: BriefInput): List<BriefSegment> {
    val dayPart = DayPart.at(input.at.toLocalTime())
    val lookingAhead = Duration.between(input.now, input.at) > Duration.ofMinutes(10)
    val sentences = listOfNotNull(
        calendar(input, dayPart),
        if (lookingAhead) null else people(input),
        weather(input),
        tasks(input),
        alarm(input, dayPart),
        if (lookingAhead) null else music(input),
    ).take(3)
    if (sentences.isEmpty()) return listOf(plain("${input.dateText}."))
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

private fun people(input: BriefInput): List<BriefSegment>? {
    val senders = input.messages.distinctBy { it.sender }
    fun name(m: BriefMessage) = bold(trimTitle(m.sender), BriefTarget.Notification(m.key))
    return when (senders.size) {
        0 -> null
        1 -> listOf(name(senders[0]), plain(" sent a message."))
        2 -> listOf(name(senders[0]), plain(" and "), name(senders[1]), plain(" sent messages."))
        else -> listOf(bold("${number(senders.size)} people".sentence()), plain(" sent messages."))
    }
}

private fun weather(input: BriefInput): List<BriefSegment>? {
    val at = input.at
    fun time(t: LocalDateTime) = formatTime(t.toLocalTime(), input.is24Hour)
    val hours = input.hours.sortedBy { it.time }
    // Some providers only forecast every six hours; anything older is stale.
    val current = hours.lastOrNull { it.time <= at && it.time > at.minusHours(6) }
    if (current != null && current.wet) {
        val end = hours.firstOrNull { it.time > at && !it.wet }
        if (end != null) {
            val word = if (current.snow) "Snow" else "Rain"
            return listOf(plain("$word until "), bold(time(end.time), BriefTarget.Weather), plain("."))
        }
    } else {
        val wet = hours.firstOrNull { it.time > at && it.time <= at.plusHours(12) && it.wet }
        if (wet != null) {
            val word = if (wet.snow) "Snow" else "Rain"
            return listOf(plain("$word from "), bold(time(wet.time), BriefTarget.Weather), plain("."))
        }
    }
    if (at.toLocalTime() < LocalTime.of(15, 0)) {
        val high = hours.filter { it.time.toLocalDate() == at.toLocalDate() }.maxOfOrNull { it.kelvin }
        if (high != null) {
            val degrees = if (input.fahrenheit) high * 9 / 5 - 459.67 else high - 273.15
            return listOf(
                plain("A high of "),
                bold("${Math.round(degrees)}°", BriefTarget.Weather),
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
    if (part != DayPart.Evening && part != DayPart.Night) return null
    if (alarm <= input.at || alarm > input.at.plusHours(24)) return null
    return listOf(
        plain("Your alarm is set for "),
        bold(formatTime(alarm.toLocalTime(), input.is24Hour), BriefTarget.Alarm),
        plain("."),
    )
}

private fun music(input: BriefInput): List<BriefSegment>? {
    val music = input.music ?: return null
    return listOf(
        bold(
            trimTitle(music.title),
            if (music.playing) BriefTarget.MusicOpen else BriefTarget.MusicResume,
        ),
        plain(if (music.playing) " is playing." else " is paused."),
    )
}
