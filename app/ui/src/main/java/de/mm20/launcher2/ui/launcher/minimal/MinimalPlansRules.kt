package de.mm20.launcher2.ui.launcher.minimal

import de.mm20.launcher2.ui.launcher.today.trimTitle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.time.temporal.WeekFields
import java.util.Locale

internal const val PLAN_DAYS = 7

// ---- The week ----

internal data class PlanEvent(
    val key: String,
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean = false,
)

internal data class PlanTodo(val key: String, val title: String, val due: LocalDate, val done: Boolean)

/** Events and to-dos of one day. All-day events come first, then the rest by time. */
internal data class PlanDay(val date: LocalDate, val events: List<PlanEvent>, val todos: List<PlanTodo>) {
    val open: Int get() = todos.count { !it.done }
}

/** Whether [event] takes place on [date], also if it started before. One that ends at midnight doesn't reach the next day. */
private fun isOn(event: PlanEvent, date: LocalDate): Boolean {
    if (event.start.toLocalDate() == date) return true
    return event.start < date.atStartOfDay() && event.end > date.atStartOfDay()
}

/** Today and the six days after it. */
internal fun planWeek(today: LocalDate, events: List<PlanEvent>, todos: List<PlanTodo>): List<PlanDay> =
    List(PLAN_DAYS) { offset ->
        val date = today.plusDays(offset.toLong())
        PlanDay(
            date,
            events.filter { isOn(it, date) }.sortedWith(compareBy({ !it.allDay }, { it.start }, { it.title })),
            todos.filter { it.due == date },
        )
    }

/** What is in front of an event on [date]: its time, or when it ends if it started on an earlier day. */
internal fun eventLabel(event: PlanEvent, date: LocalDate, strings: PlansStrings): String = when {
    event.allDay -> strings.allDay
    event.start.toLocalDate() == date -> strings.shortTime(event.start.toLocalTime())
    event.end.toLocalDate() == date -> strings.until(strings.shortTime(event.end.toLocalTime()))
    else -> strings.allDay
}

// ---- Sentences ----

/** What a tapped part of the sentence opens. */
internal object PlanTap {
    const val Calendar = 0
    const val Todos = 1
    /** The event in [PlanBrief.event] */
    const val Event = 2
    const val Notes = 3
}

internal data class PlanBrief(val parts: List<SentencePart>, val event: PlanEvent? = null)

/** Where the words come from: string resources in the app, plain English in tests. Templates have `%1$s`, `%2$s`... */
internal interface PlansStrings {
    val today: String
    val allDay: String
    val has: String
    val hasBoth: String
    val clear: String
    val isFirst: String
    val isNext: String
    val isAt: String
    val jotted: String
    val jottedNone: String
    fun until(time: String): String
    fun weekday(date: LocalDate): String
    /** A time as in the sentence on home, with am/pm. */
    fun time(time: LocalTime): String
    /** A time for a narrow column, without am/pm. */
    fun shortTime(time: LocalTime): String
    /** "three events" */
    fun events(count: Int): String
    fun todos(count: Int): String
    fun notes(count: Int): String
}

/** "Today has three events and one to-do. Standup is first, at 9:30." Says nothing about an event that has begun. */
internal fun weekBrief(day: PlanDay, now: LocalDateTime, strings: PlansStrings): PlanBrief {
    val name = SentenceArg(if (day.date == now.toLocalDate()) strings.today else strings.weekday(day.date))
    val events = day.events.size.takeIf { it > 0 }?.let { SentenceArg(strings.events(it), PlanTap.Calendar) }
    val todos = day.open.takeIf { it > 0 }?.let { SentenceArg(strings.todos(it), PlanTap.Todos) }
    val count = when {
        events != null && todos != null -> sentence(strings.hasBoth, listOf(name, events, todos))
        events != null || todos != null -> sentence(strings.has, listOf(name, (events ?: todos)!!))
        else -> sentence(strings.clear, listOf(name))
    }
    val timed = day.events.filter { !it.allDay && it.start.toLocalDate() == day.date }
    val next = timed.firstOrNull { it.start > now } ?: return PlanBrief(count)
    val template = when {
        timed.size == 1 -> strings.isAt
        next === timed.first() -> strings.isFirst
        else -> strings.isNext
    }
    val args = listOf(SentenceArg(trimTitle(next.title), PlanTap.Event), SentenceArg(strings.time(next.start.toLocalTime())))
    return PlanBrief(count + SentencePart(" ") + sentence(template, args), next)
}

internal fun notesBrief(count: Int, strings: PlansStrings): PlanBrief = PlanBrief(
    if (count == 0) listOf(SentencePart(strings.jottedNone))
    else sentence(strings.jotted, listOf(SentenceArg(strings.notes(count), PlanTap.Notes)))
)

// ---- What is typed ----

/** [note] is the text if it is saved as a note, [todo] the one for a to-do, without its day. */
internal data class Draft(val note: String, val todo: String, val isTodo: Boolean, val day: Int?)

/**
 * Words that set the day of a to-do, with how many days away they are. English ones always work, also short;
 * in the language of the device only whole words, as its short ones may be something else ("so" in German).
 */
internal fun dayWords(today: LocalDate, locale: Locale, todayWord: String, tomorrowWord: String): Map<String, Int> =
    buildMap {
        fun add(word: String, offset: Int) = put(word.lowercase(locale), offset)
        for (day in DayOfWeek.entries) {
            val offset = (day.value - today.dayOfWeek.value).mod(7)
            add(day.getDisplayName(TextStyle.FULL, locale), offset)
            add(day.name, offset)
            add(day.name.take(3), offset)
        }
        for (word in listOf("tues", "thur", "thurs")) put(word, getValue(word.take(3)))
        add(todayWord, 0); add("today", 0)
        add(tomorrowWord, 1); add("tomorrow", 1)
    }

/** "Call the bank mon" becomes a to-do for Monday, and so does anything after a dash. Other text is a note. */
internal fun parseDraft(typed: String, words: Map<String, Int>, locale: Locale): Draft {
    val dashed = typed.trimStart().startsWith("-")
    val text = typed.trim().removePrefix("-").trim()
    val rest = text.substringBeforeLast(' ', "").trimEnd()
    val day = if (rest.isEmpty()) null else words[text.substringAfterLast(' ').lowercase(locale)]
    fun String.capitalized() = replaceFirstChar { it.uppercase(locale) }
    return Draft(
        note = text.capitalized(),
        todo = (if (day != null) rest else text).capitalized(),
        isTodo = dashed || day != null,
        day = day,
    )
}

// ---- The daily note ----

/** A line in the daily note with the time it was written. */
internal data class Jot(val time: LocalTime, val text: String)

private val jotPattern = Regex("""^\s*[-*+]\s+(\d{1,2}):(\d{2})\s+(\S.*)$""")

internal fun jotLine(jot: Jot): String =
    String.format(Locale.ROOT, "- %02d:%02d %s", jot.time.hour, jot.time.minute, jot.text)

/** The list items of a daily note that begin with a time, in their order. The rest of the note is left alone. */
internal fun readJots(note: String): List<Jot> = note.lines().mapNotNull { line ->
    val (hour, minute, text) = jotPattern.find(line)?.destructured ?: return@mapNotNull null
    if (hour.toInt() > 23 || minute.toInt() > 59) return@mapNotNull null
    Jot(LocalTime.of(hour.toInt(), minute.toInt()), text.trim())
}

private val momentTokens = Regex(
    """\[([^\]]*)]|YYYY|YY|Q|MMMM|MMM|MM|M|DDDD|DDD|DD|Do|D|dddd|ddd|dd|d|gggg|GGGG|ww|w|WW|W|HH|H|hh|h|mm|m|ss|s|A|a"""
)

/** Formats [at] like moment.js, which is what Obsidian names daily notes with. May contain slashes for folders. */
internal fun momentFormat(format: String, at: LocalDateTime, locale: Locale): String =
    momentTokens.replace(format) { match ->
        fun pad(n: Int, digits: Int = 2) = n.toString().padStart(digits, '0')
        val weeks = WeekFields.of(locale)
        val hour12 = (at.hour + 11) % 12 + 1
        when (match.value) {
            "YYYY" -> pad(at.year, 4)
            "YY" -> pad(at.year % 100)
            "Q" -> ((at.monthValue + 2) / 3).toString()
            "MMMM" -> at.month.getDisplayName(TextStyle.FULL, locale)
            "MMM" -> at.month.getDisplayName(TextStyle.SHORT, locale)
            "MM" -> pad(at.monthValue)
            "M" -> at.monthValue.toString()
            "DDDD" -> pad(at.dayOfYear, 3)
            "DDD" -> at.dayOfYear.toString()
            "DD" -> pad(at.dayOfMonth)
            "Do" -> ordinal(at.dayOfMonth)
            "D" -> at.dayOfMonth.toString()
            "dddd" -> at.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            "ddd" -> at.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            "dd" -> at.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2)
            "d" -> (at.dayOfWeek.value % 7).toString()
            "gggg" -> pad(at.get(weeks.weekBasedYear()), 4)
            "GGGG" -> pad(at.get(IsoFields.WEEK_BASED_YEAR), 4)
            "ww" -> pad(at.get(weeks.weekOfWeekBasedYear()))
            "w" -> at.get(weeks.weekOfWeekBasedYear()).toString()
            "WW" -> pad(at.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
            "W" -> at.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR).toString()
            "HH" -> pad(at.hour)
            "H" -> at.hour.toString()
            "hh" -> pad(hour12)
            "h" -> hour12.toString()
            "mm" -> pad(at.minute)
            "m" -> at.minute.toString()
            "ss" -> pad(at.second)
            "s" -> at.second.toString()
            "A" -> if (at.hour < 12) "AM" else "PM"
            "a" -> if (at.hour < 12) "am" else "pm"
            else -> match.groupValues[1] // [text] is taken as it is
        }
    }

private fun ordinal(n: Int) = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

private val templateVariables = Regex("""\{\{\s*(title|date|time)\s*(?::([^}]*))?\}\}""")

/** The text a new daily note begins with, from Obsidian's [template] for it. */
internal fun fillNoteTemplate(template: String, title: String, at: LocalDateTime, locale: Locale): String =
    templateVariables.replace(template) { match ->
        val format = match.groupValues[2].trim()
        when (match.groupValues[1]) {
            "title" -> title
            "date" -> momentFormat(format.ifEmpty { "YYYY-MM-DD" }, at, locale)
            else -> momentFormat(format.ifEmpty { "HH:mm" }, at, locale)
        }
    }
