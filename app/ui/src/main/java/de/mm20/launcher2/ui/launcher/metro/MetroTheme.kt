package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.preferences.MetroLook
import de.mm20.launcher2.ui.base.LocalTime
import de.mm20.launcher2.ui.launcher.pages.PageFontFamily
import de.mm20.launcher2.ui.launcher.pages.PageLook
import de.mm20.launcher2.ui.launcher.pages.PageTone
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex
import java.time.Instant
import java.time.ZoneId

/** The look and the sky as all Metro pages show them. Also read outside of composition, for the backdrop. */
internal object MetroThemes : PageLook {
    var look by mutableStateOf(MetroLook.Sky)
    var sky by mutableStateOf(metroSkyAt(java.time.LocalTime.now().hour))

    val palette: MetroPalette get() = metroPalette(look, sky)

    override val tone: PageTone get() = palette.tone

    /** The ground that all Metro pages share */
    override val backdrop: Modifier get() = Modifier.background(palette.ground)
}

/** Keeps [MetroThemes.sky] on the time of day while it is composed. */
@Composable
internal fun FollowMetroSky() {
    val millis = LocalTime.current
    val hour = remember(millis) { Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).hour }
    LaunchedEffect(hour) { MetroThemes.sky = metroSkyAt(hour) }
}

/** One font for all of Metro, so that it can change without touching the screens. */
internal val MetroFontFamily = PageFontFamily

/** The same font, narrowed, for the big numerals on the tiles */
internal val MetroNumeralFamily = GoogleSansFlex(mapOf("wdth" to 75f))

/** Layout changes: tiles unfolding and folding back */
internal val MetroEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
internal const val MetroMoveMs = 260

/** Changes of the sky and the look */
internal const val MetroSkyMs = 400

/** A press on a tile or key */
internal const val MetroPressMs = 100

/** Supporting text on a tile and in the finder's rows */
internal val MetroLineStyle = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W500, fontSize = 16.sp, lineHeight = 21.sp)

/** The big number on a tile. Give [size] in dp turned to sp, so that it doesn't grow with the font scale. */
internal fun metroNumeralStyle(size: TextUnit) = TextStyle(
    fontFamily = MetroNumeralFamily,
    fontWeight = FontWeight.W600,
    fontSize = size,
    lineHeight = size,
    letterSpacing = (-0.03).em,
    fontFeatureSettings = "tnum",
)
