package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.music.PlaybackPosition
import de.mm20.launcher2.weather.Forecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class MetroProviderRulesTest {
    private val zone = ZoneId.of("America/Los_Angeles")
    private val now = Instant.parse("2026-11-02T06:00:00Z").toEpochMilli()

    @Test fun `weather uses local day and actual upcoming source points`() {
        val current = forecast(-1, 288.0, 291.0)
        val midnight = forecast(2, 280.0, 299.0)
        val morning = forecast(5, 283.0)
        val window = metroWeatherWindow(listOf(forecast(-4, 289.0), current, forecast(0, Double.NaN), midnight, morning,
            forecast(8, 290.0)), now, zone)
        assertEquals(current, window.current)
        assertEquals(291.0, window.high ?: Double.NaN, 0.0)
        assertEquals(listOf(midnight, morning), window.hours)
    }

    @Test fun `weather does not invent a current reading or hourly forecast`() {
        val next = forecast(3, 290.0)
        val window = metroWeatherWindow(listOf(forecast(-4, 288.0), forecast(0, 0.0), next), now, zone)
        assertNull(window.current)
        assertEquals(listOf(next), window.hours)
        assertEquals(MetroWeatherWindow(), metroWeatherWindow(emptyList(), now, zone))
    }

    @Test fun `media position uses its monotonic anchor and advertised speed`() {
        assertEquals(4_000L, PlaybackPosition(1_000L, 2_000L, 1.5f, 5_000L).at(4_000L))
        assertEquals(5_000L, PlaybackPosition(1_000L, 2_000L, 1.5f, 5_000L).at(10_000L))
        assertEquals(1_000L, PlaybackPosition(1_000L, 2_000L, 0f, 5_000L).at(10_000L))
        assertEquals(1_000L, PlaybackPosition(1_000L, 0L, 1f, null).at(10_000L))
    }

    private fun forecast(hoursFromNow: Int, temperature: Double, max: Double? = null): Forecast = Forecast(
        timestamp = now + hoursFromNow * 3_600_000L, temperature = temperature, maxTemp = max,
        icon = Forecast.UNKNOWN, condition = "", location = "", provider = "", updateTime = now,
    )
}
