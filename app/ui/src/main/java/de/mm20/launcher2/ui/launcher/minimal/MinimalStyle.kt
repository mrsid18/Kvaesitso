package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex
import java.time.LocalTime

/** The five moments the Minimal launcher distinguishes. Tone, app weights and copy follow them. */
enum class DayPart(val tone: MinimalTone) {
    Morning(tone(0xFFC9DCE6, 0xFF10242E, 0xFF3F5867, 0xFFB4CCD8)),
    Midday(tone(0xFFDDE9E4, 0xFF12261F, 0xFF4A5F58, 0xFFC8D9D2)),
    Afternoon(tone(0xFFF1DDA9, 0xFF2A2410, 0xFF665A34, 0xFFE3CB8D)),
    Evening(tone(0xFFE9B48F, 0xFF2E160B, 0xFF5C3826, 0xFFDA9F77)),
    Night(tone(0xFF101A2C, 0xFFE4EAF2, 0xFF98A7BD, 0xFF1C2A42, isDark = true));

    companion object {
        fun at(time: LocalTime): DayPart = when {
            time.hour < 5 || time.hour >= 21 -> Night
            time.hour < 11 -> Morning
            time.hour < 14 -> Midday
            time < LocalTime.of(17, 30) -> Afternoon
            else -> Evening
        }
    }
}

@Immutable
data class MinimalTone(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val soft: Color,
    val isDark: Boolean,
)

private fun tone(background: Long, ink: Long, muted: Long, soft: Long, isDark: Boolean = false) =
    MinimalTone(Color(background), Color(ink), Color(muted), Color(soft), isDark)

/** Variable font, FontWeight 100..900 in steps of 100. */
val MinimalFontFamily = GoogleSansFlex(emptyMap())
