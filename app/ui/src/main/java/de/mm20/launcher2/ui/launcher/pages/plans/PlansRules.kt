package de.mm20.launcher2.ui.launcher.pages.plans

import de.mm20.launcher2.ui.launcher.pages.people.SentenceArg
import de.mm20.launcher2.ui.launcher.pages.people.SentencePart
import de.mm20.launcher2.ui.launcher.pages.people.sentence
import de.mm20.launcher2.ui.launcher.today.trimTitle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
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
