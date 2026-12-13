package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.preferences.MinimalTheme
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
    val background: Color get() = paint.colors.first()
    val isDark: Boolean get() = ink.luminance() > background.luminance()
}

/** The chosen theme. The pages also need it outside of composition, for system bars and backdrops. */
internal object MinimalThemes {
    var current by mutableStateOf(MinimalTheme.Daylight)

    fun now(): MinimalTone = current.tone(DayPart.at(LocalTime.now()))
}

internal fun MinimalTheme.tone(part: DayPart): MinimalTone = Tones.getValue(this)[part.ordinal]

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

private fun sun(ink: Long, muted: Long, disc: Long, glow: Long, sky: Long, x: Float, y: Float) =
    tone(ink, muted, paint(MinimalPaint.Kind.Sun, sky, glow, disc, x = x, y = y))

private fun bloom(ink: Long, muted: Long, base: Long, top: Long, middle: Long, bottom: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Bloom, base, top, middle, bottom))

private fun dunes(ink: Long, muted: Long, sky: Long, far: Long, mid: Long, near: Long, front: Long) =
    tone(ink, muted, paint(MinimalPaint.Kind.Dunes, sky, far, mid, near, front))

private fun paint(kind: MinimalPaint.Kind, vararg colors: Long, x: Float = 0f, y: Float = 0f) =
    MinimalPaint(kind, colors.map { Color(it) }, x, y)

/** One tone per [DayPart], in their order. */
private fun byDay(vararg tones: MinimalTone): List<MinimalTone> = tones.asList()
private fun allDay(tone: MinimalTone): List<MinimalTone> = DayPart.entries.map { tone }

// Ink and muted come first. Muted keeps 4.5:1 to every color of its background.
private val Tones: Map<MinimalTheme, List<MinimalTone>> = mapOf(
    MinimalTheme.Daylight to byDay(
        daylight(0xFF10242E, 0xFF3F5867, 0xFFC9DCE6, 0xFFB4CCD8),
        daylight(0xFF12261F, 0xFF4A5F58, 0xFFDDE9E4, 0xFFC8D9D2),
        daylight(0xFF2A2410, 0xFF665A34, 0xFFF1DDA9, 0xFFE3CB8D),
        daylight(0xFF2E160B, 0xFF5C3826, 0xFFE9B48F, 0xFFDA9F77),
        daylight(0xFFE4EAF2, 0xFF98A7BD, 0xFF101A2C, 0xFF1C2A42),
    ),
    MinimalTheme.Horizon to byDay(
        horizon(0xFF0C2029, 0xFF415156, 0xFFA9C8DC, 0xFFD5DDD8, 0xFFF6D9BC),
        horizon(0xFF0B2422, 0xFF344E4F, 0xFF8FC3E6, 0xFFBFDDEB, 0xFFE8F0E4),
        horizon(0xFF261C08, 0xFF5E5339, 0xFFB9D3DA, 0xFFF0DFAE, 0xFFF4C878),
        horizon(0xFF260B0E, 0xFF583430, 0xFFDB9BA6, 0xFFEFA981, 0xFFF9CF94),
        horizon(0xFFEAF0F8, 0xFFAFB8C5, 0xFF070D1C, 0xFF122140, 0xFF30466C),
    ),
    MinimalTheme.Sun to byDay(
        sun(0xFF0C2029, 0xFF4B585A, 0xFFFFE3B8, 0xFFE6DDC7, 0xFFBCD3DF, x = 0.84f, y = 0.62f),
        sun(0xFF0B2422, 0xFF4C605D, 0xFFFFFBE6, 0xFFE9F0E8, 0xFFC6DFEB, x = 0.66f, y = 0.33f),
        sun(0xFF261C08, 0xFF675B40, 0xFFFFF6DA, 0xFFF9EAC4, 0xFFEFD79F, x = 0.84f, y = 0.43f),
        sun(0xFF260B0E, 0xFF5B3A31, 0xFFFFDDA6, 0xFFF6C79A, 0xFFE7A487, x = 0.84f, y = 0.65f),
        sun(0xFFEAF0F8, 0xFFB1BAC7, 0xFF33476A, 0xFF243450, 0xFF0C1526, x = 0.76f, y = 0.33f),
    ),
    MinimalTheme.SunDark to byDay(
        sun(0xFFEAF2F5, 0xFFCED2D3, 0xFF7E4A35, 0xFF46342F, 0xFF0F1E29, x = 0.84f, y = 0.62f),
        sun(0xFFE8F5EF, 0xFFCBDCD9, 0xFF2A6275, 0xFF1B4251, 0xFF0C212D, x = 0.66f, y = 0.33f),
        sun(0xFFFBF1DC, 0xFFE2D7C0, 0xFF7A541A, 0xFF4C3614, 0xFF1F180D, x = 0.84f, y = 0.43f),
        sun(0xFFFCE9E0, 0xFFE2CAC0, 0xFF8E3B26, 0xFF59251A, 0xFF240F0E, x = 0.84f, y = 0.65f),
        sun(0xFFE4EAF3, 0xFFA1A7B3, 0xFF2B3A55, 0xFF182031, 0xFF04070D, x = 0.76f, y = 0.33f),
    ),
    MinimalTheme.Bands to byDay(
        bands(0xFF0C2029, 0xFF374A53, 0xFF9DC0D6, 0xFFEDF1EA),
        bands(0xFF0B2422, 0xFF3E5852, 0xFF9FD6CB, 0xFFF1F5DC),
        bands(0xFF261C08, 0xFF5A4A2B, 0xFFF3B562, 0xFFFCEEC8),
        bands(0xFF260B0E, 0xFF593734, 0xFFE89B9B, 0xFFFBDDB0),
        bands(0xFFEAF0F8, 0xFFA3ACB9, 0xFF263E60, 0xFF0A1120),
    ),
    MinimalTheme.Bloom to byDay(
        bloom(0xFF0C2029, 0xFF465355, 0xFFDCE6E0, 0xFFF5C3B0, 0xFFA9CFE0, 0xFFF3E0A4),
        bloom(0xFF0B2422, 0xFF405950, 0xFFE4EFD9, 0xFF9ADBC4, 0xFFF9E78F, 0xFFB0DAF2),
        bloom(0xFF261C08, 0xFF544528, 0xFFF5DFB8, 0xFFF4A98A, 0xFFF9D66B, 0xFFCFDDA6),
        bloom(0xFF260B0E, 0xFF553331, 0xFFEBB09C, 0xFFF8C86F, 0xFFE892A6, 0xFFD8B4C8),
        bloom(0xFFEAF0F8, 0xFFADB7C3, 0xFF0F1B2B, 0xFF1E4A52, 0xFF43304F, 0xFF0C3450),
    ),
    MinimalTheme.BloomDark to byDay(
        bloom(0xFFEAF2F5, 0xFFB2B8B9, 0xFF101A20, 0xFF5E3732, 0xFF1B4B60, 0xFF50451F),
        bloom(0xFFE8F5EF, 0xFFB6C8C1, 0xFF0B1A16, 0xFF12543F, 0xFF55501A, 0xFF154869),
        bloom(0xFFFBF1DC, 0xFFCFC2AA, 0xFF1D140B, 0xFF6C3421, 0xFF654A12, 0xFF3B4A1C),
        bloom(0xFFFCE9E0, 0xFFD4BDB7, 0xFF1E0E12, 0xFF6E4417, 0xFF702642, 0xFF46304F),
        bloom(0xFFE4EAF3, 0xFF8B939E, 0xFF04070C, 0xFF0C2C31, 0xFF271B30, 0xFF071F33),
    ),
    MinimalTheme.Dunes to byDay(
        dunes(0xFF0C2029, 0xFF32454E, 0xFFE9EEEB, 0xFFD6E0E0, 0xFFC2D2D7, 0xFFADC4CD, 0xFF9CB7C3),
        dunes(0xFF0B2422, 0xFF354C44, 0xFFEFF4E5, 0xFFDEE9D1, 0xFFCADCBB, 0xFFB5CEA6, 0xFFA5C196),
        dunes(0xFF261C08, 0xFF4E3F24, 0xFFFBEFD2, 0xFFF6DFB0, 0xFFEFCB8C, 0xFFE5B872, 0xFFDBA964),
        dunes(0xFF260B0E, 0xFF4B2B29, 0xFFFBDFC6, 0xFFF5C6A8, 0xFFECAD92, 0xFFE29A86, 0xFFD88D7D),
        dunes(0xFFEAF0F8, 0xFF959DAB, 0xFF22314E, 0xFF1B2842, 0xFF152036, 0xFF10192B, 0xFF0B1220),
    ),
    MinimalTheme.BlackWhite to allDay(flat(0xFFFFFFFF, 0xFF8C8C8C, 0xFF000000)),
    MinimalTheme.BlackAmber to allDay(flat(0xFFFFC46B, 0xFF94723E, 0xFF000000)),
    MinimalTheme.BlackMint to allDay(flat(0xFFA5EBCB, 0xFF5B8170, 0xFF000000)),
    MinimalTheme.PrintBlue to allDay(flat(0xFF1B2FA8, 0xFF4A50B1, 0xFFF9CDD3)),
    MinimalTheme.PrintGreen to allDay(flat(0xFF0B4A38, 0xFF36614A, 0xFFFBCB9B)),
    MinimalTheme.PrintRed to allDay(flat(0xFFA3121F, 0xFFA93940, 0xFFC6E8D5)),
    MinimalTheme.SignalYellow to allDay(flat(0xFF000000, 0xFF6B5A04, 0xFFFFD60A)),
    MinimalTheme.SignalOrange to allDay(flat(0xFF000000, 0xFF542809, 0xFFFF7A1A)),
    MinimalTheme.SignalSky to allDay(flat(0xFF000000, 0xFF2B4E63, 0xFF6FC7FF)),
)

/** Variable font, FontWeight 100..900 in steps of 100. */
val MinimalFontFamily = GoogleSansFlex(emptyMap())
