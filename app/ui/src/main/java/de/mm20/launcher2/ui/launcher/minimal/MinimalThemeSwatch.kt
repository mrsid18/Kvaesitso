package de.mm20.launcher2.ui.launcher.minimal

import de.mm20.launcher2.ui.launcher.today.DayPart
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.preferences.MinimalColors
import de.mm20.launcher2.ui.R

/** Drawn in the settings where the wallpaper would show through */
internal val WallpaperStandIn = Brush.linearGradient(listOf(Color(0xFF2F6FB0), Color(0xFFE08A5B), Color(0xFF4B3A6B)))

/**
 * A taste of [look] for the settings. The afternoon, as many look alike at night. Auto shows its night
 * beside it.
 */
@Composable
internal fun MinimalThemeSwatch(look: MinimalLook, modifier: Modifier = Modifier) {
    val parts = if (look.colors == MinimalColors.Auto) listOf(DayPart.Afternoon to "A", DayPart.Night to "a")
    else listOf(DayPart.Afternoon to "Aa")
    val shape = RoundedCornerShape(8.dp)
    val photo = if (look.background != MinimalBackground.Wallpaper) Modifier else Modifier.background(WallpaperStandIn)
    Row(
        modifier
            .size(width = 48.dp, height = 40.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clearAndSetSemantics { },
    ) {
        for ((part, text) in parts) {
            val tone = look.tone(part)
            Box(
                Modifier.weight(1f).fillMaxHeight().clipToBounds().then(photo).minimalBackground(tone),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, color = tone.ink, fontFamily = MinimalFontFamily, fontWeight = FontWeight.W600, fontSize = 17.sp)
            }
        }
    }
}

@get:StringRes
internal val MinimalBackground.label: Int
    get() = when (this) {
        MinimalBackground.Plain -> R.string.minimal_background_plain
        MinimalBackground.Horizon -> R.string.minimal_background_horizon
        MinimalBackground.Sun -> R.string.minimal_background_sun
        MinimalBackground.Bands -> R.string.minimal_background_bands
        MinimalBackground.Bloom -> R.string.minimal_background_bloom
        MinimalBackground.Dunes -> R.string.minimal_background_dunes
        MinimalBackground.Window -> R.string.minimal_background_window
        MinimalBackground.Wallpaper -> R.string.wallpaper
    }

@get:StringRes
internal val MinimalColors.label: Int
    get() = when (this) {
        MinimalColors.Light -> R.string.minimal_colors_light
        MinimalColors.Dark -> R.string.minimal_colors_dark
        MinimalColors.Black -> R.string.minimal_colors_black
        MinimalColors.Auto -> R.string.minimal_colors_auto
    }
