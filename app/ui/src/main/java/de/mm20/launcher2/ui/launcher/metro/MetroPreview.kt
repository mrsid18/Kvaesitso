package de.mm20.launcher2.ui.launcher.metro

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.mm20.launcher2.preferences.MetroLook
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.base.LocalTime
import de.mm20.launcher2.ui.launcher.minimal.WallpaperStandIn
import org.koin.compose.koinInject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Home in small: the sheet in the colors of the chosen look and the current sky, and the bar under it. */
@Composable
internal fun MetroPreview(modifier: Modifier) {
    val uiSettings = koinInject<UiSettings>()
    val look by remember { uiSettings.homeScreenMetroLook }.collectAsStateWithLifecycle(null)
    val shown = look
    if (shown == null) {
        Box(modifier) // Keeps the place until the look is loaded
        return
    }
    val now = Instant.ofEpochMilli(LocalTime.current).atZone(ZoneId.systemDefault())
    val palette = metroPalette(shown, metroSkyAt(now.hour))
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "H:mm" else "h:mm"
    val time = DateTimeFormatter.ofPattern(pattern).format(now)
    val placements = remember { metroPack(MetroSheetSizes) }
    val rows = metroRows(placements)
    val density = LocalDensity.current
    val photo = if (shown != MetroLook.Wallpaper) Modifier else Modifier.background(WallpaperStandIn)

    BoxWithConstraints(modifier.then(photo).background(palette.ground)) {
        val edge = maxWidth * 0.05f
        Column(Modifier.fillMaxSize().padding(start = edge, end = edge, top = edge * 2, bottom = edge)) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val gap = maxWidth * 0.015f
                val unit = (maxWidth - gap * (MetroColumns - 1)) / MetroColumns
                val pitch = (maxHeight + gap) / rows
                val wide = maxWidth * 0.07f
                val narrow = maxWidth * 0.02f
                placements.forEachIndexed { i, p ->
                    val fill = palette.row(p.y)
                    // A see-through fill alone doesn't say how light the tile is
                    val ink = metroInk(fill.compositeOver(palette.ground.compositeOver(Color.Black)))
                    val corners = p.sheetCorners(rows)
                    val shape = RoundedCornerShape(
                        topStart = if (corners.topStart) wide else narrow,
                        topEnd = if (corners.topEnd) wide else narrow,
                        bottomEnd = if (corners.bottomEnd) wide else narrow,
                        bottomStart = if (corners.bottomStart) wide else narrow,
                    )
                    val width = unit * p.size.width + gap * (p.size.width - 1)
                    val height = pitch * p.size.height - gap
                    Box(
                        Modifier
                            .offset((unit + gap) * p.x, pitch * p.y)
                            .size(width, height)
                            .background(fill, shape),
                    ) {
                        if (i == MetroClockSlot) {
                            // Sized with the tile, not with the font scale
                            val numeral = with(density) { (width * 0.36f).toSp() }
                            BasicText(
                                time,
                                modifier = Modifier.padding(width * 0.12f),
                                style = metroNumeralStyle(numeral).copy(color = ink),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (i == MetroTodaySlot) Column(
                            Modifier.padding(width * 0.14f),
                            verticalArrangement = Arrangement.spacedBy(height * 0.09f),
                        ) {
                            for (length in listOf(1f, 0.85f, 0.6f)) {
                                Box(Modifier.fillMaxWidth(length).height(height * 0.07f).background(ink, CircleShape))
                            }
                        }
                    }
                }
            }
            Box(
                Modifier
                    .padding(top = edge)
                    .fillMaxWidth()
                    .height(edge * 3)
                    .background(palette.control, CircleShape),
            )
        }
    }
}
