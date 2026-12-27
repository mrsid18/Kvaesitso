package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.preferences.MinimalColors
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex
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

@Immutable
data class MinimalTone(
    val paint: MinimalPaint,
    val ink: Color,
    val muted: Color,
    val soft: Color,
) {
    /** The main color of [paint], for what has to blend into it */
    val background: Color get() = paint.colors.first().copy(alpha = 1f)
    val isDark: Boolean get() = ink.luminance() > background.luminance()
}

/** What the user picked in the settings. */
@Immutable
data class MinimalLook(val background: MinimalBackground, val colors: MinimalColors)

/** The look as all pages show it. Also read outside of composition, for the system bars. */
internal object MinimalThemes {
    var current by mutableStateOf(MinimalLook(MinimalBackground.Plain, MinimalColors.Light))

    /** Follows the home page, also while its slider looks ahead. The pages share one background. */
    var part by mutableStateOf(DayPart.at(LocalTime.now()))

    val tone: MinimalTone get() = current.tone(part)

    /** The shared background. Blends when the tone changes. */
    val backdrop: Modifier = Modifier.composed {
        val paint = animatePaintAsState(tone.paint, 300)
        minimalBackground { paint.value }
    }
}

internal fun MinimalLook.tone(part: DayPart): MinimalTone {
    val shown = when {
        colors != MinimalColors.Auto -> colors
        part == DayPart.Night -> MinimalColors.Black
        else -> MinimalColors.Light
    }
    val tones = Tones.getValue(shown)
    if (background == MinimalBackground.Wallpaper) {
        val plain = tones.getValue(MinimalBackground.Plain)[part.ordinal]
        return plain.copy(
            paint = plain.paint.copy(colors = plain.paint.colors.map { it.copy(alpha = WallpaperWash) }),
            // Closer to ink, as the wallpaper can be of any color
            muted = lerp(plain.muted, plain.ink, 0.75f),
        )
    }
    return tones.getValue(background)[part.ordinal]
}

/** How much the color covers the wallpaper: enough to read large text on any wallpaper. */
internal const val WallpaperWash = 0.55f

private fun tone(ink: Long, muted: Long, paint: MinimalPaint, soft: Color = Color(ink).copy(alpha = 0.1f)) =
    MinimalTone(paint, Color(ink), Color(muted), soft)

private fun flat(ink: Long, muted: Long, background: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Flat, background))

private fun daylight(ink: Long, muted: Long, background: Long, soft: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Flat, background), Color(soft))

private fun horizon(ink: Long, muted: Long, top: Long, middle: Long, bottom: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Horizon, top, middle, bottom))

private fun bands(ink: Long, muted: Long, top: Long, bottom: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Bands, top, bottom))

private fun sun(ink: Long, muted: Long, disc: Long, glow: Long, sky: Long, x: Float, y: Float, rim: Long = 0) =
    tone(ink, muted, paint(MinimalPaint.Kind.Sun, sky, glow, disc, x = x, y = y, rim = rim))

private fun bloom(ink: Long, muted: Long, base: Long, top: Long, middle: Long, bottom: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Bloom, base, top, middle, bottom))

private fun dunes(ink: Long, muted: Long, sky: Long, far: Long, mid: Long, near: Long, front: Long, rim: Long = 0) =
    tone(ink, muted, paint(MinimalPaint.Kind.Dunes, sky, far, mid, near, front, rim = rim))

private fun window(ink: Long, muted: Long, wall: Long, light: Long, x: Float, y: Float) =
    tone(ink, muted, paint(MinimalPaint.Kind.Window, wall, light, x = x, y = y))

private fun paint(kind: MinimalPaint.Kind, vararg colors: Long, x: Float = 0f, y: Float = 0f, rim: Long = 0) =
    MinimalPaint(kind, colors.map { Color(it) }, x, y, Color(rim))

/** One tone per [DayPart], in their order. */
private fun byDay(vararg tones: MinimalTone): List<MinimalTone> = tones.asList()
private fun allDay(tone: MinimalTone): List<MinimalTone> = DayPart.entries.map { tone }

// Ink and muted come first. Muted keeps 4.5:1 to every color of its background. A rim only has to keep 3:1 to ink.
private val Tones: Map<MinimalColors, Map<MinimalBackground, List<MinimalTone>>> = mapOf(
    MinimalColors.Light to mapOf(
        MinimalBackground.Plain to byDay(
            daylight(0xFF10242E, 0xFF3F5867, 0xFFC9DCE6, 0xFFB4CCD8),
            daylight(0xFF12261F, 0xFF4A5F58, 0xFFDDE9E4, 0xFFC8D9D2),
            daylight(0xFF2A2410, 0xFF665A34, 0xFFF1DDA9, 0xFFE3CB8D),
            daylight(0xFF2E160B, 0xFF5C3826, 0xFFE9B48F, 0xFFDA9F77),
            daylight(0xFFE4EAF2, 0xFF98A7BD, 0xFF101A2C, 0xFF1C2A42),
        ),
        MinimalBackground.Horizon to byDay(
            horizon(0xFF0C2029, 0xFF415156, 0xFFA9C8DC, 0xFFD5DDD8, 0xFFF6D9BC),
            horizon(0xFF0B2422, 0xFF344E4F, 0xFF8FC3E6, 0xFFBFDDEB, 0xFFE8F0E4),
            horizon(0xFF261C08, 0xFF5E5339, 0xFFB9D3DA, 0xFFF0DFAE, 0xFFF4C878),
            horizon(0xFF260B0E, 0xFF583430, 0xFFDB9BA6, 0xFFEFA981, 0xFFF9CF94),
            horizon(0xFFEAF0F8, 0xFFAFB8C5, 0xFF070D1C, 0xFF122140, 0xFF30466C),
        ),
        MinimalBackground.Sun to byDay(
            sun(0xFF0C2029, 0xFF4B585A, 0xFFFFE3B8, 0xFFE6DDC7, 0xFFBCD3DF, x = 0.84f, y = 0.62f),
            sun(0xFF0B2422, 0xFF4C605D, 0xFFFFFBE6, 0xFFE9F0E8, 0xFFC6DFEB, x = 0.66f, y = 0.33f),
            sun(0xFF261C08, 0xFF675B40, 0xFFFFF6DA, 0xFFF9EAC4, 0xFFEFD79F, x = 0.84f, y = 0.43f),
            sun(0xFF260B0E, 0xFF5B3A31, 0xFFFFDDA6, 0xFFF6C79A, 0xFFE7A487, x = 0.84f, y = 0.65f),
            sun(0xFFEAF0F8, 0xFFB1BAC7, 0xFF33476A, 0xFF243450, 0xFF0C1526, x = 0.76f, y = 0.33f),
        ),
        MinimalBackground.Bands to byDay(
            bands(0xFF0C2029, 0xFF374A53, 0xFF9DC0D6, 0xFFEDF1EA),
            bands(0xFF0B2422, 0xFF3E5852, 0xFF9FD6CB, 0xFFF1F5DC),
            bands(0xFF261C08, 0xFF5A4A2B, 0xFFF3B562, 0xFFFCEEC8),
            bands(0xFF260B0E, 0xFF593734, 0xFFE89B9B, 0xFFFBDDB0),
            bands(0xFFEAF0F8, 0xFFA3ACB9, 0xFF263E60, 0xFF0A1120),
        ),
        MinimalBackground.Bloom to byDay(
            bloom(0xFF0C2029, 0xFF465355, 0xFFDCE6E0, 0xFFF5C3B0, 0xFFA9CFE0, 0xFFF3E0A4),
            bloom(0xFF0B2422, 0xFF405950, 0xFFE4EFD9, 0xFF9ADBC4, 0xFFF9E78F, 0xFFB0DAF2),
            bloom(0xFF261C08, 0xFF544528, 0xFFF5DFB8, 0xFFF4A98A, 0xFFF9D66B, 0xFFCFDDA6),
            bloom(0xFF260B0E, 0xFF553331, 0xFFEBB09C, 0xFFF8C86F, 0xFFE892A6, 0xFFD8B4C8),
            bloom(0xFFEAF0F8, 0xFFADB7C3, 0xFF0F1B2B, 0xFF1E4A52, 0xFF43304F, 0xFF0C3450),
        ),
        MinimalBackground.Dunes to byDay(
            dunes(0xFF0C2029, 0xFF32454E, 0xFFE9EEEB, 0xFFD6E0E0, 0xFFC2D2D7, 0xFFADC4CD, 0xFF9CB7C3),
            dunes(0xFF0B2422, 0xFF354C44, 0xFFEFF4E5, 0xFFDEE9D1, 0xFFCADCBB, 0xFFB5CEA6, 0xFFA5C196),
            dunes(0xFF261C08, 0xFF4E3F24, 0xFFFBEFD2, 0xFFF6DFB0, 0xFFEFCB8C, 0xFFE5B872, 0xFFDBA964),
            dunes(0xFF260B0E, 0xFF4B2B29, 0xFFFBDFC6, 0xFFF5C6A8, 0xFFECAD92, 0xFFE29A86, 0xFFD88D7D),
            dunes(0xFFEAF0F8, 0xFF959DAB, 0xFF22314E, 0xFF1B2842, 0xFF152036, 0xFF10192B, 0xFF0B1220),
        ),
        MinimalBackground.Window to byDay(
            window(0xFF0C2029, 0xFF506066, 0xFFD5DCDB, 0xFFFFF1D6, x = 0.86f, y = 0.32f),
            window(0xFF0B2422, 0xFF556865, 0xFFDDE7E1, 0xFFFFFDEE, x = 0.72f, y = 0.6f),
            window(0xFF261C08, 0xFF695C40, 0xFFEBD9AE, 0xFFFFF3CF, x = 0.66f, y = 0.48f),
            window(0xFF260B0E, 0xFF5F3C34, 0xFFDFA98A, 0xFFFFD9A0, x = 0.58f, y = 0.36f),
            window(0xFFEAF0F8, 0xFFA4ACB7, 0xFF101A2C, 0xFF2C3E5E, x = 0.8f, y = 0.3f),
        ),
    ),
    MinimalColors.Dark to mapOf(
        MinimalBackground.Plain to byDay(
            flat(0xFFEAF2F5, 0xFF8C969C, 0xFF14212A),
            flat(0xFFE8F5EF, 0xFF8A9893, 0xFF12221D),
            flat(0xFFFBF1DC, 0xFF9C9482, 0xFF241D10),
            flat(0xFFFCE9E0, 0xFF9F8C84, 0xFF28150F),
            flat(0xFFE4EAF3, 0xFF848993, 0xFF090E18),
        ),
        MinimalBackground.Horizon to byDay(
            horizon(0xFFEAF2F5, 0xFFA4ADB2, 0xFF0E1A24, 0xFF1D2F3A, 0xFF4A3B32),
            horizon(0xFFE8F5EF, 0xFFA5B5B3, 0xFF0A1E26, 0xFF143440, 0xFF24484A),
            horizon(0xFFFBF1DC, 0xFFBBB4A3, 0xFF17170F, 0xFF352A14, 0xFF5A4018),
            horizon(0xFFFCE9E0, 0xFFC8B7B2, 0xFF1C0E1A, 0xFF43201F, 0xFF703A20),
            horizon(0xFFE4EAF3, 0xFF8F949C, 0xFF04070E, 0xFF0A1424, 0xFF1A2A45),
        ),
        MinimalBackground.Sun to byDay(
            sun(0xFFEAF2F5, 0xFFCED2D3, 0xFF7E4A35, 0xFF46342F, 0xFF0F1E29, x = 0.84f, y = 0.62f),
            sun(0xFFE8F5EF, 0xFFCBDCD9, 0xFF2A6275, 0xFF1B4251, 0xFF0C212D, x = 0.66f, y = 0.33f),
            sun(0xFFFBF1DC, 0xFFE2D7C0, 0xFF7A541A, 0xFF4C3614, 0xFF1F180D, x = 0.84f, y = 0.43f),
            sun(0xFFFCE9E0, 0xFFE2CAC0, 0xFF8E3B26, 0xFF59251A, 0xFF240F0E, x = 0.84f, y = 0.65f),
            sun(0xFFE4EAF3, 0xFFA1A7B3, 0xFF2B3A55, 0xFF182031, 0xFF04070D, x = 0.76f, y = 0.33f),
        ),
        MinimalBackground.Bands to byDay(
            bands(0xFFEAF2F5, 0xFFA7B6BD, 0xFF2A4756, 0xFF0E181E),
            bands(0xFFE8F5EF, 0xFFA0B8B1, 0xFF1F4B43, 0xFF0A1815),
            bands(0xFFFBF1DC, 0xFFC3B397, 0xFF5A3F18, 0xFF1C150A),
            bands(0xFFFCE9E0, 0xFFC0A19C, 0xFF5E2C2E, 0xFF1E0E0E),
            bands(0xFFE4EAF3, 0xFF8C96A7, 0xFF1B2C46, 0xFF05080F),
        ),
        MinimalBackground.Bloom to byDay(
            bloom(0xFFEAF2F5, 0xFFB2B8B9, 0xFF101A20, 0xFF5E3732, 0xFF1B4B60, 0xFF50451F),
            bloom(0xFFE8F5EF, 0xFFB6C8C1, 0xFF0B1A16, 0xFF12543F, 0xFF55501A, 0xFF154869),
            bloom(0xFFFBF1DC, 0xFFCFC2AA, 0xFF1D140B, 0xFF6C3421, 0xFF654A12, 0xFF3B4A1C),
            bloom(0xFFFCE9E0, 0xFFD4BDB7, 0xFF1E0E12, 0xFF6E4417, 0xFF702642, 0xFF46304F),
            bloom(0xFFE4EAF3, 0xFF8B939E, 0xFF04070C, 0xFF0C2C31, 0xFF271B30, 0xFF071F33),
        ),
        MinimalBackground.Dunes to byDay(
            dunes(0xFFEAF2F5, 0xFF9CA7AD, 0xFF2B3C46, 0xFF23333C, 0xFF1B2931, 0xFF141F26, 0xFF0D161B),
            dunes(0xFFE8F5EF, 0xFF98AAA3, 0xFF243F35, 0xFF1D342B, 0xFF162822, 0xFF101E19, 0xFF0A1511),
            dunes(0xFFFBF1DC, 0xFFB4A78E, 0xFF4A3819, 0xFF3C2D14, 0xFF2F230F, 0xFF22190B, 0xFF171107),
            dunes(0xFFFCE9E0, 0xFFBBA199, 0xFF55302A, 0xFF462622, 0xFF371D1A, 0xFF291513, 0xFF1B0D0C),
            dunes(0xFFE4EAF3, 0xFF88909E, 0xFF141E32, 0xFF101829, 0xFF0C1320, 0xFF080D17, 0xFF05080F),
        ),
        MinimalBackground.Window to byDay(
            window(0xFFEAF2F5, 0xFFBDC6CA, 0xFF162128, 0xFF5A4E3C, x = 0.86f, y = 0.32f),
            window(0xFFE8F5EF, 0xFFC1CFC9, 0xFF11201C, 0xFF3A5A50, x = 0.72f, y = 0.6f),
            window(0xFFFBF1DC, 0xFFD6CCB9, 0xFF211A0F, 0xFF6B5022, x = 0.66f, y = 0.48f),
            window(0xFFFCE9E0, 0xFFD3C0B8, 0xFF241310, 0xFF7A3E24, x = 0.58f, y = 0.36f),
            window(0xFFE4EAF3, 0xFF9BA1AA, 0xFF080D16, 0xFF26364F, x = 0.8f, y = 0.3f),
        ),
    ),
    MinimalColors.Black to mapOf(
        MinimalBackground.Plain to allDay(flat(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000)),
        MinimalBackground.Horizon to byDay(
            horizon(0xFFFFFFFF, 0xFFA9A9A9, 0xFF000000, 0xFF000000, 0xFF24404F),
            horizon(0xFFFFFFFF, 0xFFB2B2B2, 0xFF000000, 0xFF000000, 0xFF1C4A45),
            horizon(0xFFFFFFFF, 0xFFAFAFAF, 0xFF000000, 0xFF000000, 0xFF5A3A10),
            horizon(0xFFFFFFFF, 0xFFABABAB, 0xFF000000, 0xFF000000, 0xFF6A2A14),
            horizon(0xFFFFFFFF, 0xFF939393, 0xFF000000, 0xFF000000, 0xFF1C2A44),
        ),
        MinimalBackground.Sun to byDay(
            sun(0xFFFFFFFF, 0xFF969696, 0xFF000000, 0xFF16303D, 0xFF000000, x = 0.84f, y = 0.62f, rim = 0xFF6496AF),
            sun(0xFFFFFFFF, 0xFF9B9B9B, 0xFF000000, 0xFF12363A, 0xFF000000, x = 0.66f, y = 0.33f, rim = 0xFF5C9C94),
            sun(0xFFFFFFFF, 0xFF9F9F9F, 0xFF000000, 0xFF4A2F0C, 0xFF000000, x = 0.84f, y = 0.43f, rim = 0xFFBD8030),
            sun(0xFFFFFFFF, 0xFF959595, 0xFF000000, 0xFF4E1C10, 0xFF000000, x = 0.84f, y = 0.65f, rim = 0xFFC4593A),
            sun(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF1C2230, 0xFF000000, x = 0.76f, y = 0.33f, rim = 0xFF8A93A5),
        ),
        MinimalBackground.Bands to byDay(
            bands(0xFFFFFFFF, 0xFF9B9B9B, 0xFF1E3440, 0xFF000000),
            bands(0xFFFFFFFF, 0xFF9F9F9F, 0xFF173A34, 0xFF000000),
            bands(0xFFFFFFFF, 0xFF9F9F9F, 0xFF46300F, 0xFF000000),
            bands(0xFFFFFFFF, 0xFF959595, 0xFF4A1F1A, 0xFF000000),
            bands(0xFFFFFFFF, 0xFF8D8D8D, 0xFF18243A, 0xFF000000),
        ),
        MinimalBackground.Bloom to byDay(
            bloom(0xFFFFFFFF, 0xFF949494, 0xFF000000, 0xFF3A211D, 0xFF0F2E3B, 0xFF2F2912),
            bloom(0xFFFFFFFF, 0xFF999999, 0xFF000000, 0xFF0A3527, 0xFF33300E, 0xFF0C2C40),
            bloom(0xFFFFFFFF, 0xFF989898, 0xFF000000, 0xFF432012, 0xFF3D2C0A, 0xFF232C10),
            bloom(0xFFFFFFFF, 0xFF9A9A9A, 0xFF000000, 0xFF452A0D, 0xFF461728, 0xFF2A1D30),
            bloom(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF081F23, 0xFF1A1221, 0xFF05141F),
        ),
        MinimalBackground.Dunes to byDay(
            dunes(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, rim = 0xFF5F8799),
            dunes(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, rim = 0xFF5C9080),
            dunes(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, rim = 0xFFB07D35),
            dunes(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, rim = 0xFFB5583C),
            dunes(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, rim = 0xFF66748F),
        ),
        MinimalBackground.Window to byDay(
            window(0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000, 0xFF3A3228, x = 0.86f, y = 0.32f),
            window(0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000, 0xFF24382F, x = 0.72f, y = 0.6f),
            window(0xFFFFFFFF, 0xFFA5A5A5, 0xFF000000, 0xFF4A3614, x = 0.66f, y = 0.48f),
            window(0xFFFFFFFF, 0xFFA0A0A0, 0xFF000000, 0xFF55291A, x = 0.58f, y = 0.36f),
            window(0xFFFFFFFF, 0xFF929292, 0xFF000000, 0xFF1E293A, x = 0.8f, y = 0.3f),
        ),
    ),
)

/** Variable font, FontWeight 100..900 in steps of 100. */
val MinimalFontFamily = GoogleSansFlex(emptyMap())
