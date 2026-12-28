package de.mm20.launcher2.ui.launcher.today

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

/** The sentences of the brief. Each is a whole template, so that translators can reorder its parts. */
enum class BriefText {
    /** The word that is tapped in [NothingElse]. */
    CalendarWord,
    /** %1$s title, %2$s time */
    RunsUntil,
    /** %1$s title, %2$s time */
    IsFirstAt,
    /** %1$s title, %2$s time */
    IsAt,
    /** %1$s time */
    TomorrowStartsAt,
    /** %1$s the word for calendar */
    NothingElse,
    /** %1$s time, for the four below */
    RainUntil, SnowUntil, RainFrom, SnowFrom,
    /** %1$s temperature */
    HighToday,
    /** %1$s temperature */
    Outside,
    /** %1$s temperature, %2$s condition */
    OutsideWithCondition,
    /** %1$s time */
    AlarmSet,
}

/** Where the words come from: string resources in the app, plain English in tests. Placeholders are `%1$s`, `%2$s`... */
interface BriefStrings {
    fun template(text: BriefText): String

    /** "%1$s is due today." or its plural: %1$s is the title or [tasks]. */
    fun dueToday(count: Int): String

    /** The tapped part of the plural sentence, e.g. "Two tasks". */
    fun tasks(count: Int): String

    /** A time of day as the home clock shows it, with am/pm in 12-hour format. */
    fun time(time: LocalTime, is24Hour: Boolean): String
}

/** A value for a placeholder. Never parsed, so it may contain anything. */
internal class BriefArg(
    val text: String,
    val bold: Boolean = false,
    val target: BriefTarget = BriefTarget.None,
)

private val placeholder = Regex("%(?:%|(\\d+)[$]s)")

/** Splits [template] around its placeholders: plain text, and the [args] in their place. `%%` is a percent sign. */
internal fun fill(template: String, args: List<BriefArg>): List<BriefSegment> {
    val result = mutableListOf<BriefSegment>()
    val pending = StringBuilder()
    fun flush() {
        if (pending.isNotEmpty()) result += BriefSegment(pending.toString())
        pending.setLength(0)
    }
    var last = 0
    for (m in placeholder.findAll(template)) {
        pending.append(template, last, m.range.first)
        last = m.range.last + 1
        val index = m.groupValues[1]
        if (index.isEmpty()) { pending.append('%'); continue }
        val arg = args.getOrNull((index.toIntOrNull() ?: 0) - 1) ?: continue
        flush()
        result += BriefSegment(arg.text, arg.bold, arg.target)
    }
    pending.append(template, last, template.length)
    flush()
    return result
}

internal fun trimTitle(title: String): String =
    if (title.length > MAX_TITLE) title.take(MAX_TITLE - 1).trimEnd() + "…" else title

private fun plain(text: String) = BriefSegment(text)
private fun title(title: String) = BriefArg(trimTitle(title), true, BriefTarget.Calendar)

/** The home sentence for [input]: up to three sources, most relevant first. Empty if there is nothing to say. */
fun buildBrief(input: BriefInput, strings: BriefStrings): List<BriefSegment> {
    val dayPart = DayPart.at(input.at.toLocalTime())
    val alarm = alarm(input, dayPart, strings)
    // An alarm about to ring matters more than anything else
    val soon = input.alarm?.let { it <= input.at.plusHours(1) } == true
    val weather = weather(input, strings)
    val sentences = listOfNotNull(
        alarm.takeIf { soon },
        calendar(input, dayPart, strings),
        weather,
        tasks(input, strings),
        alarm.takeUnless { soon },
        if (weather == null) currentWeather(input, strings) else null, // nice to know, so only if there is room
    ).take(3)
    return sentences.flatMapIndexed { i, s -> if (i == 0) s else listOf(plain(" ")) + s }
}

private fun calendar(input: BriefInput, part: DayPart, strings: BriefStrings): List<BriefSegment>? {
    val at = input.at
    fun time(t: LocalDateTime) = strings.time(t.toLocalTime(), input.is24Hour)
    val today = input.events.filter { it.start.toLocalDate() == at.toLocalDate() }.sortedBy { it.start }
    // Events that end on another day would read as ending today.
    val running = input.events.filter { it.start <= at && it.end > at && it.end <= at.plusHours(12) }.minByOrNull { it.start }
    if (running != null) {
        return fill(strings.template(BriefText.RunsUntil), listOf(title(running.title), BriefArg(time(running.end))))
    }
    val next = today.firstOrNull { it.start > at }
    if (next != null) {
        val first = today.first() === next && next.start.toLocalTime() < LocalTime.of(11, 0)
        return fill(
            strings.template(if (first) BriefText.IsFirstAt else BriefText.IsAt),
            listOf(title(next.title), BriefArg(time(next.start))),
        )
    }
    if (part == DayPart.Evening || part == DayPart.Night) {
        val tomorrow = input.events
            .filter { it.start.toLocalDate() == at.toLocalDate().plusDays(1) }
            .minByOrNull { it.start }
        return tomorrow?.let {
            fill(strings.template(BriefText.TomorrowStartsAt), listOf(BriefArg(time(it.start), true, BriefTarget.Calendar)))
        }
    }
    if (input.calendarGranted && today.isNotEmpty()) {
        val word = BriefArg(strings.template(BriefText.CalendarWord), true, BriefTarget.Calendar)
        return fill(strings.template(BriefText.NothingElse), listOf(word))
    }
    return null
}

// Same target as the temperature next to it
private fun iconOf(hour: BriefHour?): List<BriefSegment> =
    if (hour?.icon == null) emptyList() else listOf(BriefSegment("", target = BriefTarget.Weather, icon = hour.icon))

private fun degrees(kelvin: Double, fahrenheit: Boolean): String =
    "${Math.round(if (fahrenheit) kelvin * 9 / 5 - 459.67 else kelvin - 273.15)}°"

private fun weatherArg(text: String) = BriefArg(text, true, BriefTarget.Weather)

/** Some providers only forecast every six hours; anything older is stale. */
private fun hourAt(input: BriefInput): BriefHour? =
    input.hours.filter { it.time <= input.at && it.time > input.at.minusHours(6) }.maxByOrNull { it.time }

private fun currentWeather(input: BriefInput, strings: BriefStrings): List<BriefSegment>? {
    val hour = hourAt(input) ?: return null
    val condition = hour.condition?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.lowercase() }
    val temperature = weatherArg(degrees(hour.kelvin, input.fahrenheit))
    return iconOf(hour) + if (condition != null) {
        fill(strings.template(BriefText.OutsideWithCondition), listOf(temperature, BriefArg(condition)))
    } else fill(strings.template(BriefText.Outside), listOf(temperature))
}

/** When rain or snow starts or stops. */
private fun wetChange(input: BriefInput, strings: BriefStrings): List<BriefSegment>? {
    val at = input.at
    fun time(t: LocalDateTime) = weatherArg(strings.time(t.toLocalTime(), input.is24Hour))
    val hours = input.hours.sortedBy { it.time }
    val current = hourAt(input)
    if (current != null && current.wet) {
        val end = hours.firstOrNull { it.time > at && !it.wet }
        if (end != null) {
            val text = if (current.snow) BriefText.SnowUntil else BriefText.RainUntil
            return iconOf(current) + fill(strings.template(text), listOf(time(end.time)))
        }
    } else {
        val wet = hours.firstOrNull { it.time > at && it.time <= at.plusHours(12) && it.wet }
        if (wet != null) {
            val text = if (wet.snow) BriefText.SnowFrom else BriefText.RainFrom
            return iconOf(wet) + fill(strings.template(text), listOf(time(wet.time)))
        }
    }
    return null
}

/** Rain or snow on the way, else the high of the day while it is still to come. */
private fun weather(input: BriefInput, strings: BriefStrings): List<BriefSegment>? {
    wetChange(input, strings)?.let { return it }
    val at = input.at
    if (at.toLocalTime() < LocalTime.of(15, 0)) {
        val high = input.hours.filter { it.time.toLocalDate() == at.toLocalDate() }.maxOfOrNull { it.kelvin }
        if (high != null) {
            return iconOf(hourAt(input)) +
                    fill(strings.template(BriefText.HighToday), listOf(weatherArg(degrees(high, input.fahrenheit))))
        }
    }
    return null
}

private fun tasks(input: BriefInput, strings: BriefStrings): List<BriefSegment>? {
    val due = input.tasks.filter { it.due.toLocalDate() == input.at.toLocalDate() }
    if (due.isEmpty()) return null
    val subject = if (due.size == 1) title(due[0].title)
    else BriefArg(strings.tasks(due.size), true, BriefTarget.Calendar)
    return fill(strings.dueToday(due.size), listOf(subject))
}

/** The time of the alarm, if it is near enough to matter. */
private fun alarmTime(input: BriefInput, part: DayPart, strings: BriefStrings): String? {
    val alarm = input.alarm ?: return null
    // Within 8 hours, like Kvaesitso's clock widget. From the evening on also the one for tomorrow.
    val hours = if (part == DayPart.Evening || part == DayPart.Night) 24L else 8L
    if (alarm <= input.at || alarm > input.at.plusHours(hours)) return null
    return strings.time(alarm.toLocalTime(), input.is24Hour)
}

private fun alarm(input: BriefInput, part: DayPart, strings: BriefStrings): List<BriefSegment>? {
    val time = BriefArg(alarmTime(input, part, strings) ?: return null, true, BriefTarget.Alarm)
    return fill(strings.template(BriefText.AlarmSet), listOf(time))
}

/** The weather now, in a few words. */
data class GlanceWeather(
    val temperature: String,
    /** When rain or snow starts or stops, else the condition, e.g. "Partly cloudy". */
    val detail: String?,
    val icon: BriefIcon?,
)

/** What a clock has beside the time: the next alarm if it is near, and the weather. */
data class Glance(val alarm: String? = null, val weather: GlanceWeather? = null)

fun buildGlance(input: BriefInput, strings: BriefStrings): Glance = Glance(
    alarm = alarmTime(input, DayPart.at(input.at.toLocalTime()), strings),
    weather = hourAt(input)?.let { hour ->
        // A sentence of its own in the brief, only a few words here
        val change = wetChange(input, strings)?.joinToString("") { it.text }?.removeSuffix(".")
        GlanceWeather(
            temperature = degrees(hour.kelvin, input.fahrenheit),
            detail = change ?: hour.condition?.takeIf { it.isNotBlank() },
            icon = hour.icon,
        )
    },
)
