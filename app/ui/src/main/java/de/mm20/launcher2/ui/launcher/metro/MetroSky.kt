package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.preferences.MetroLook

/**
 * The sky the Metro tiles are colored like, by the time of day. Each row of the sheet takes one step of
 * it, top to bottom; [ground] fills the screen behind the sheet.
 */
internal enum class MetroSky(val steps: List<Color>, val ground: Color) {
    Dawn(sky(0xFF17365F, 0xFF23507F, 0xFF346E9E, 0xFF8FB8CC, 0xFFBFD3D3, 0xFFF0D9B0, 0xFFF4BC86, 0xFFEE9A66), Color(0xFF081424)),
    Day(sky(0xFF0B4F8C, 0xFF14609F, 0xFF1F70B0, 0xFF86BFE3, 0xFFA6D1EC, 0xFFC3E0F0, 0xFFD6E9E6, 0xFFD3E3BE), Color(0xFF06203A)),
    Dusk(sky(0xFF1D2145, 0xFF37305F, 0xFF5E3A6E, 0xFF8E4269, 0xFFB44655, 0xFFF08D5B, 0xFFF6AE69, 0xFFFBCF86), Color(0xFF0E0F22)),
    Night(sky(0xFF13233F, 0xFF182C4B, 0xFF1D3657, 0xFF234062, 0xFF2A4A6C, 0xFF315577, 0xFF396082, 0xFF426B8D), Color(0xFF060C18));

    /** The color of a tile whose top is in [row]. Rows past the last step keep the last one. */
    fun row(row: Int): Color = steps[row.coerceIn(0, steps.lastIndex)]
}

private fun sky(vararg argb: Long) = argb.map { Color(it) }

/** 05:00 to 09:59 is dawn, 10:00 to 16:59 day, 17:00 to 20:59 dusk, the rest night. */
internal fun metroSkyAt(hour: Int): MetroSky = when (hour) {
    in 5..9 -> MetroSky.Dawn
    in 10..16 -> MetroSky.Day
    in 17..20 -> MetroSky.Dusk
    else -> MetroSky.Night
}

/** Text on the light steps of the sky */
internal val MetroInkDark = Color(0xFF0B1726)

/** The opaque color a tile's [fill] stands for. A translucent one stands on black. */
internal fun metroSolid(fill: Color): Color = fill.compositeOver(Color.Black)

/** Text and icons on [fill]: white on the dark fills, deep blue on the light ones. */
internal fun metroInk(fill: Color): Color = if (metroSolid(fill).luminance() > 0.2f) MetroInkDark else Color.White

/** Secondary text, and keys that can't be used, on the ground */
internal val MetroMuted = Color(0xFF8496AB)

/** Controls on the ground: the bar under the sheet */
internal val MetroControl = Color(0x1FFFFFFF)

/** The colors of all Metro pages. */
internal data class MetroPalette(
    /** Fills of the tiles, by row */
    val steps: List<Color>,
    /** Behind the tiles */
    val ground: Color,
    /** Secondary text on [ground] */
    val muted: Color,
    /** Controls on [ground] */
    val control: Color,
) {
    /** The color of a tile whose top is in [row]. Rows past the last step keep the last one. */
    fun row(row: Int): Color = steps[row.coerceIn(0, steps.lastIndex)]
}

internal fun metroPalette(look: MetroLook, sky: MetroSky): MetroPalette = when (look) {
    MetroLook.Sky -> MetroPalette(sky.steps, sky.ground, MetroMuted, MetroControl)
    // A quarter of the sky, so that the time of day still shows
    MetroLook.Black -> MetroPalette(
        sky.steps.map { it.copy(alpha = 0.25f).compositeOver(Color.Black) },
        Color.Black, MetroMuted, MetroControl,
    )
    // Readable on any wallpaper, so the colors of the sky are left out
    MetroLook.Wallpaper -> MetroPalette(
        sky.steps.map { Color.White.copy(alpha = 0.12f) },
        Color.Black.copy(alpha = 0.65f), Color.White.copy(alpha = 0.8f), MetroControl,
    )
}
