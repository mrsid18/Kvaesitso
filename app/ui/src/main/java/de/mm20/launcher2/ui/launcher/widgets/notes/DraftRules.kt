package de.mm20.launcher2.ui.launcher.widgets.notes

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** What is typed as a to-do: its title, and how many days away it is, null if no day was typed. */
internal data class Draft(val todo: String, val day: Int?)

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

/** "Call the bank mon" is for Monday. A dash in front is dropped. */
internal fun parseDraft(typed: String, words: Map<String, Int>, locale: Locale): Draft {
    val text = typed.trim().removePrefix("-").trim()
    val rest = text.substringBeforeLast(' ', "").trimEnd()
    val day = if (rest.isEmpty()) null else words[text.substringAfterLast(' ').lowercase(locale)]
    return Draft((if (day != null) rest else text).replaceFirstChar { it.uppercase(locale) }, day)
}
