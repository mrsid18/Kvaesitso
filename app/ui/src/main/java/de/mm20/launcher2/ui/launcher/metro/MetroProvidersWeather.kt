package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.weather.Forecast
import java.time.Instant
import java.time.ZoneId

internal data class MetroWeatherWindow(
    val current: Forecast? = null,
    val high: Double? = null,
    val hours: List<Forecast> = emptyList(),
)

// The repository returns chronological forecasts, sometimes at coarser than hourly intervals.
internal fun metroWeatherWindow(forecasts: List<Forecast>, now: Long, zone: ZoneId): MetroWeatherWindow {
    val hour = 60 * 60 * 1000L
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val valid = forecasts.filter { it.temperature.validTemperature() }
    val current = valid.lastOrNull { it.timestamp in (now - 3 * hour)..now }
    val high = valid.asSequence().filter { it.timestamp in start until end }
        .map { maxOf(it.temperature, it.maxTemp?.takeIf(Double::validTemperature) ?: it.temperature) }.maxOrNull()
    val hours = valid.asSequence().filter { it.timestamp > now && it.timestamp <= now + 7 * hour }.take(7).toList()
    return MetroWeatherWindow(current, high, hours)
}

private fun Double.validTemperature() = isFinite() && this > 0.0
