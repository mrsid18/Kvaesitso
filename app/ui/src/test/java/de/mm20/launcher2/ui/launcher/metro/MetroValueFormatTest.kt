package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class MetroValueFormatTest {
    @Test fun storageUsesDecimalUnitsAndLocaleDigits() {
        assertEquals("0" to MetroStorageUnit.B, metroFreeStorage(0, Locale.US))
        assertEquals("999" to MetroStorageUnit.B, metroFreeStorage(999, Locale.US))
        assertEquals("1" to MetroStorageUnit.KB, metroFreeStorage(1_000, Locale.US))
        assertEquals("3.5" to MetroStorageUnit.GB, metroFreeStorage(3_500_000_000, Locale.US))
        assertEquals("3,5" to MetroStorageUnit.GB, metroFreeStorage(3_500_000_000, Locale.GERMANY))
    }

    @Test fun batteryUsesTheReportedScaleAndLocaleAndRejectsMissingData() {
        assertEquals("75%", metroBatteryPercent(3, 4, Locale.US))
        val french = metroBatteryPercent(3, 4, Locale.FRANCE)!!
        assertEquals("75", french.filter(Char::isDigit))
        assertEquals('%', french.last())
        assertTrue(Character.isSpaceChar(french[2]))
        assertNull(metroBatteryPercent(-1, 100, Locale.US))
        assertNull(metroBatteryPercent(0, 0, Locale.US))
        assertNull(metroBatteryPercent(101, 100, Locale.US))
    }

    @Test fun alarmUsesTheZoneHourCycleAndLocalizedDigits() {
        val timestamp = Instant.parse("2026-08-18T19:05:00Z").toEpochMilli()
        assertEquals("7:05 PM", metroAlarmTime(timestamp, ZoneOffset.UTC, Locale.US, twelveHour = true))
        assertEquals("21:05", metroAlarmTime(timestamp, ZoneId.of("Europe/Berlin"), Locale.GERMANY, twelveHour = false))
        assertEquals("١٩:٠٥", metroAlarmTime(timestamp, ZoneOffset.UTC, Locale.forLanguageTag("ar-EG"), twelveHour = false))
    }
}
