package de.mm20.launcher2.ui.launcher.minimal

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.preferences.MinimalTheme
import de.mm20.launcher2.ui.R

/** A taste of [theme] for the settings. Always the afternoon, at night most themes look alike. */
@Composable
internal fun MinimalThemeSwatch(theme: MinimalTheme, modifier: Modifier = Modifier) {
    val tone = theme.tone(DayPart.Afternoon)
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .size(width = 48.dp, height = 40.dp)
            .clip(shape)
            .minimalBackground(tone)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text("Aa", color = tone.ink, fontFamily = MinimalFontFamily, fontWeight = FontWeight.W600, fontSize = 17.sp)
    }
}

@get:StringRes
internal val MinimalTheme.label: Int
    get() = when (this) {
        MinimalTheme.Daylight -> R.string.minimal_theme_daylight
        MinimalTheme.Horizon -> R.string.minimal_theme_horizon
        MinimalTheme.Sun -> R.string.minimal_theme_sun
        MinimalTheme.SunDark -> R.string.minimal_theme_sun_dark
        MinimalTheme.Bands -> R.string.minimal_theme_bands
        MinimalTheme.Bloom -> R.string.minimal_theme_bloom
        MinimalTheme.BloomDark -> R.string.minimal_theme_bloom_dark
        MinimalTheme.Dunes -> R.string.minimal_theme_dunes
        MinimalTheme.BlackWhite -> R.string.minimal_theme_black_white
        MinimalTheme.BlackAmber -> R.string.minimal_theme_black_amber
        MinimalTheme.BlackMint -> R.string.minimal_theme_black_mint
        MinimalTheme.PrintBlue -> R.string.minimal_theme_print_blue
        MinimalTheme.PrintGreen -> R.string.minimal_theme_print_green
        MinimalTheme.PrintRed -> R.string.minimal_theme_print_red
        MinimalTheme.SignalYellow -> R.string.minimal_theme_signal_yellow
        MinimalTheme.SignalOrange -> R.string.minimal_theme_signal_orange
        MinimalTheme.SignalSky -> R.string.minimal_theme_signal_sky
    }
