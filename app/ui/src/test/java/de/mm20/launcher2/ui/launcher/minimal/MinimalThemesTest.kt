package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.preferences.MinimalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimalThemesTest {
    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun `text is readable on every color of every theme`() {
        for (theme in MinimalTheme.entries) for (part in DayPart.entries) {
            val tone = theme.tone(part)
            for (background in tone.paint.colors) for (text in listOf(tone.ink, tone.muted)) {
                val ratio = contrast(text, background)
                assertTrue("$theme $part: $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test
    fun `daylight keeps its colors`() {
        assertEquals(
            listOf(0xFFC9DCE6, 0xFFDDE9E4, 0xFFF1DDA9, 0xFFE9B48F, 0xFF101A2C).map { Color(it) },
            DayPart.entries.map { MinimalTheme.Daylight.tone(it).background },
        )
    }

    @Test
    fun `system bar icons follow the theme, not the time of day`() {
        assertTrue(DayPart.entries.all { MinimalTheme.BlackWhite.tone(it).isDark })
        assertTrue(DayPart.entries.none { MinimalTheme.SignalYellow.tone(it).isDark })
        assertEquals(listOf(false, false, false, false, true), DayPart.entries.map { MinimalTheme.Sun.tone(it).isDark })
    }

    @Test
    fun `paints of one kind blend, others switch at once`() {
        val morning = MinimalTheme.Sun.tone(DayPart.Morning).paint
        val midday = MinimalTheme.Sun.tone(DayPart.Midday).paint
        assertEquals(morning, lerpPaint(morning, midday, 0f))
        assertEquals(midday, lerpPaint(morning, midday, 1f))
        assertEquals(0.75f, lerpPaint(morning, midday, 0.5f).x, 0.001f)
        val black = MinimalTheme.BlackWhite.tone(DayPart.Midday).paint
        assertEquals(black, lerpPaint(morning, black, 0.1f))
    }
}
