package de.mm20.launcher2.ui.launcher.today

import java.time.LocalTime

/** The five moments the Minimal launcher distinguishes. Tone, app weights and copy follow them. */
enum class DayPart {
    Morning, Midday, Afternoon, Evening, Night;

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
