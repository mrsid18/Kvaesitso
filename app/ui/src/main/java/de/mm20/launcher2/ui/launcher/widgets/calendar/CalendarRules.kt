package de.mm20.launcher2.ui.launcher.widgets.calendar

import de.mm20.launcher2.widgets.CalendarWidgetConfig
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal const val PLAN_DAYS = 7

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

/** Where the words come from: string resources in the app, plain English in tests. */
internal interface EventStrings {
    val allDay: String
    fun until(time: String): String
    /** A time for a narrow column, without am/pm. */
    fun shortTime(time: LocalTime): String
}

/** What is in front of an event on [date]: its time, or when it ends if it started on an earlier day. */
internal fun eventLabel(event: PlanEvent, date: LocalDate, strings: EventStrings): String = when {
    event.allDay -> strings.allDay
    event.start.toLocalDate() == date -> strings.shortTime(event.start.toLocalTime())
    event.end.toLocalDate() == date -> strings.until(strings.shortTime(event.end.toLocalTime()))
    else -> strings.allDay
}

/** The day shown: [picked] while it is one of the week, otherwise today. */
internal fun pickedDay(picked: LocalDate?, today: LocalDate): LocalDate =
    picked?.takeIf { it >= today && it < today.plusDays(PLAN_DAYS.toLong()) } ?: today

/** The day of the strip under the finger at [x]. The first one is on the right if [rtl]. */
internal fun dayAt(x: Float, width: Int, rtl: Boolean): Int {
    val i = (x / width * PLAN_DAYS).toInt().coerceIn(0, PLAN_DAYS - 1)
    return if (rtl) PLAN_DAYS - 1 - i else i
}

/** The calendars the widget leaves out. Settings saved before there were several providers only have numbers. */
@Suppress("DEPRECATION")
internal fun excludedCalendars(config: CalendarWidgetConfig): List<String> =
    config.excludedCalendarIds ?: config.legacyExcludedCalendarIds?.map { "local:$it" } ?: emptyList()

/** Whether the widget shows an event or to-do. [hidden] are the keys of the items the user has hidden. */
internal fun isShown(key: String, completed: Boolean, config: CalendarWidgetConfig, hidden: Set<String>): Boolean =
    key !in hidden && (config.completedTasks || !completed)
