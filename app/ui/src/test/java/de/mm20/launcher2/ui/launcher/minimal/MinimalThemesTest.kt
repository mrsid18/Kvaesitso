package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.preferences.MinimalColors
import de.mm20.launcher2.ui.launcher.pages.colorScheme
import de.mm20.launcher2.ui.launcher.pages.lerpPaint
import de.mm20.launcher2.ui.launcher.today.DayPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimalThemesTest {
    private val looks = MinimalColors.entries.flatMap { c -> MinimalBackground.entries.map { MinimalLook(it, c) } }
    private val daylight = MinimalLook(MinimalBackground.Plain, MinimalColors.Light)
    private val sun = MinimalLook(MinimalBackground.Sun, MinimalColors.Light)
    private val black = MinimalLook(MinimalBackground.Plain, MinimalColors.Black)

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun `text is readable on every color of every look`() {
        for (look in looks) for (part in DayPart.entries) {
            val tone = look.tone(part)
            for (background in tone.paint.colors) for (text in listOf(tone.ink, tone.muted)) {
                val ratio = contrast(text, background)
                assertTrue("$look $part: $ratio", ratio >= 4.5f)
            }
            val rim = tone.paint.rim
            if (rim.alpha > 0f) assertTrue("$look $part: rim", contrast(tone.ink, rim) >= 3f)
        }
    }

    @Test
    fun `text is readable on any wallpaper`() {
        for (colors in MinimalColors.entries) for (part in DayPart.entries) {
            val tone = MinimalLook(MinimalBackground.Wallpaper, colors).tone(part)
            for (wallpaper in listOf(Color.Black, Color.White)) {
                val behind = tone.paint.colors.single().compositeOver(wallpaper)
                val ink = contrast(tone.ink, behind)
                val muted = contrast(tone.muted, behind)
                assertTrue("$colors $part on $wallpaper: $ink $muted", ink >= 4.5f && muted >= 2.5f)
            }
        }
    }

    @Test
    fun `widgets are readable on every look`() {
        for (look in looks) for (part in DayPart.entries) {
            val tone = look.tone(part)
            val scheme = tone.colorScheme()
            // On containers: menus, chips and sheets
            val container = contrast(scheme.onSurface, scheme.surfaceContainerHighest)
            assertTrue("$look $part: $container", container >= 4.5f)
            if (look.background != MinimalBackground.Wallpaper) for (background in tone.paint.colors) {
                val error = contrast(scheme.error, background)
                assertTrue("$look $part error: $error", error >= 4.5f)
            }
        }
    }

    @Test
    fun `daylight keeps its colors`() {
        assertEquals(
            listOf(0xFFC9DCE6, 0xFFDDE9E4, 0xFFF1DDA9, 0xFFE9B48F, 0xFF101A2C).map { Color(it) },
            DayPart.entries.map { daylight.tone(it).background },
        )
    }

    @Test
    fun `system bar icons follow the theme, not the time of day`() {
        assertTrue(DayPart.entries.all { black.tone(it).isDark })
        assertEquals(listOf(false, false, false, false, true), DayPart.entries.map { sun.tone(it).isDark })
    }

    @Test
    fun `paints of one kind blend, others switch at once`() {
        val morning = sun.tone(DayPart.Morning).paint
        val midday = sun.tone(DayPart.Midday).paint
        assertEquals(morning, lerpPaint(morning, midday, 0f))
        assertEquals(midday, lerpPaint(morning, midday, 1f))
        assertEquals(0.75f, lerpPaint(morning, midday, 0.5f).x, 0.001f)
        val plain = black.tone(DayPart.Midday).paint
        assertEquals(plain, lerpPaint(morning, plain, 0.1f))
    }

    @Test
    fun `auto is light by day and black at night`() {
        for (background in MinimalBackground.entries) for (part in DayPart.entries) {
            val colors = if (part == DayPart.Night) MinimalColors.Black else MinimalColors.Light
            assertEquals(
                MinimalLook(background, colors).tone(part),
                MinimalLook(background, MinimalColors.Auto).tone(part),
            )
        }
    }
}
