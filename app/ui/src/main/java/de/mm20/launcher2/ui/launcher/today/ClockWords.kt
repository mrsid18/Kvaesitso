package de.mm20.launcher2.ui.launcher.today

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import de.mm20.launcher2.ui.base.LocalTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The current time and date as home shows them. The time is without am and pm, as it is set large. */
internal data class ClockWords(val time: String, val date: String)

@Composable
internal fun clockWords(): ClockWords {
    val now = Instant.ofEpochMilli(LocalTime.current).atZone(ZoneId.systemDefault())
    val locale = Locale.getDefault()
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val time = remember(is24Hour, locale) { DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm", locale) }
    val date = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }
    return ClockWords(time.format(now), date.format(now))
}
