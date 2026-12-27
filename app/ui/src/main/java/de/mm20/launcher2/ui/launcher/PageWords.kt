package de.mm20.launcher2.ui.launcher

import android.content.Context
import android.content.res.Configuration
import android.text.format.DateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** This context in the current language, which can change without a restart. */
internal fun Context.localized(): Context =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.getDefault()) })

/** Like the home clock: the locale's best pattern, lowercase am/pm */
internal class TimeFormat(private val locale: Locale, private val is24Hour: Boolean) {
    val pattern: String = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hma")

    fun format(time: LocalTime): String {
        val text = DateTimeFormatter.ofPattern(pattern, locale).format(time)
        return if (is24Hour) text else text.lowercase(locale)
    }
}
