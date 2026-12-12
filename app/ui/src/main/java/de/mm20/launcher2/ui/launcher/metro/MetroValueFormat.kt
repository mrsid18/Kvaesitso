package de.mm20.launcher2.ui.launcher.metro

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

internal fun metroBatteryPercent(level: Int, scale: Int, locale: Locale): String? {
    if (scale <= 0 || level !in 0..scale) return null
    return NumberFormat.getPercentInstance(locale).format(level.toDouble() / scale)
}

internal enum class MetroStorageUnit(val bytes: Long) {
    B(1L), KB(1_000L), MB(1_000_000L), GB(1_000_000_000L), TB(1_000_000_000_000L),
}

internal fun metroFreeStorage(bytes: Long, locale: Locale): Pair<String, MetroStorageUnit> {
    val unit = MetroStorageUnit.entries.lastOrNull { bytes >= it.bytes } ?: MetroStorageUnit.B
    val number = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    return number.format(bytes.toDouble() / unit.bytes) to unit
}

internal fun metroAlarmTime(timestamp: Long, zone: ZoneId, locale: Locale, twelveHour: Boolean, pattern: String? = null): String {
    return metroTimeFormatter(zone, locale, twelveHour, pattern).format(Instant.ofEpochMilli(timestamp))
}

internal fun metroTimeFormatter(zone: ZoneId, locale: Locale, twelveHour: Boolean, pattern: String?): DateTimeFormatter {
    val fallback = if (twelveHour) "h:mm a" else "HH:mm"
    val format = try {
        DateTimeFormatter.ofPattern(pattern ?: fallback, locale)
    } catch (_: IllegalArgumentException) {
        // Android's locale data can return ICU pattern letters not supported by java.time.
        DateTimeFormatter.ofPattern(fallback, locale)
    }
    return format.withDecimalStyle(DecimalStyle.of(locale)).withZone(zone)
}
