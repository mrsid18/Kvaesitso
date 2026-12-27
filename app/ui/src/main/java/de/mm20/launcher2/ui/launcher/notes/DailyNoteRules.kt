package de.mm20.launcher2.ui.launcher.notes

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.time.temporal.WeekFields
import java.util.Locale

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
