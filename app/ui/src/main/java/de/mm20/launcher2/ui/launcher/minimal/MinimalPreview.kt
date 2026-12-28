package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.ui.base.LocalTime
import de.mm20.launcher2.ui.launcher.pages.WallpaperStandIn
import de.mm20.launcher2.ui.launcher.pages.pageBackground
import de.mm20.launcher2.ui.launcher.today.DayPart
import java.time.Instant
import java.time.ZoneId

/** Home in small: the clock, the apps and the two icons below, as bars on the background of the chosen look. */
@Composable
internal fun MinimalPreview(modifier: Modifier) {
    val viewModel: MinimalAppearanceVM = viewModel()
    val look by viewModel.look.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val shown = look
    if (shown == null) {
        Box(modifier) // Keeps the place until the look is loaded
        return
    }
    val time = Instant.ofEpochMilli(LocalTime.current).atZone(ZoneId.systemDefault()).toLocalTime()
    val tone = shown.tone(DayPart.at(time))
    val photo = if (shown.background != MinimalBackground.Wallpaper) Modifier else Modifier.background(WallpaperStandIn)

    Canvas(modifier.then(photo).pageBackground(tone)) {
        fun bar(top: Float, width: Float, height: Float, color: Color) = drawRoundRect(
            color,
            topLeft = Offset(size.width * 0.12f, size.height * top),
            size = Size(size.width * width, size.height * height),
            cornerRadius = CornerRadius(size.height * height / 2),
        )
        // The time, the date, and the weather
        bar(0.1f, 0.4f, 0.06f, tone.ink)
        bar(0.19f, 0.56f, 0.02f, tone.muted)
        if (weather) bar(0.235f, 0.44f, 0.02f, tone.muted)
        // The apps, falling in weight
        listOf(0.5f, 0.64f, 0.42f, 0.56f, 0.46f, 0.36f).forEachIndexed { i, width ->
            bar(0.34f + i * 0.08f, width, 0.038f - i * 0.004f, tone.ink)
        }
        for (x in listOf(0.16f, 0.84f)) {
            drawCircle(tone.ink, radius = size.width * 0.04f, center = Offset(size.width * x, size.height * 0.92f))
        }
    }
}
