package de.mm20.launcher2.ui.launcher.metro

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R

@Composable
internal fun BoxScope.MetroFaceContent(
    content: MetroTileContent,
    app: MetroApp?,
    ink: Color,
    background: Color,
    specialIcon: Int?,
    editingCorners: Boolean,
) {
    val face = content.face ?: return
    val player = (content.details as? MetroDetails.Player)?.music
    val inset = Modifier.padding(start = 14.dp, end = if (editingCorners) 48.dp else 12.dp)
    Column(Modifier.fillMaxSize().padding(bottom = 12.dp)) {
        if (player != null) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                MetroArtwork(player.art, Modifier.align(AbsoluteAlignment.TopRight)
                    .absoluteOffset(x = 46.dp, y = (-34).dp).requiredSize(170.dp))
            }
        } else {
            Column(Modifier.fillMaxWidth().weight(1f).then(inset).padding(top = 8.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                    face.number?.let {
                        MetroNumber(it, ink, 80, Modifier.fillMaxWidth().padding(end = if (editingCorners) 0.dp else 28.dp))
                    }
                }
                content.day?.let { day -> MetroDayStripContent(day, ink, Modifier.fillMaxWidth().height(24.dp).padding(bottom = 2.dp)) }
            }
        }
        face.first?.let { MetroText(it, 16, ink, inset, lines = if (face.second == null) 2 else 1) }
        face.second?.let { MetroText(it, 16, ink, inset) }
    }
    if (!editingCorners) {
        val position = Modifier.align(AbsoluteAlignment.TopRight).padding(14.dp)
        if (app != null) {
            MetroAppIcon(app, 24.dp, ink, background,
                if (player == null) position else position.clip(CircleShape).drawMetroArtMark(ink, background))
        } else {
            Icon(painterResource(specialIcon ?: R.drawable.device_thermostat_24px), null, position, tint = ink)
        }
    }
}

private fun Modifier.drawMetroArtMark(ink: Color, background: Color) =
    this.then(Modifier.drawBehind { drawCircle(background); drawCircle(ink, style = Stroke(1.dp.toPx())) })

@Composable
private fun MetroDayStripContent(strip: MetroDayStrip, ink: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (size.width < 2.dp.toPx()) return@Canvas
        drawLine(ink.copy(alpha = 0.4f), Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx())
        strip.events.forEach { (start, end) ->
            val width = ((strip.fraction(end) - strip.fraction(start)) * size.width).coerceIn(2.dp.toPx(), size.width)
            val x = (strip.fraction(start) * size.width).coerceIn(0f, size.width - width)
            drawRoundRect(ink, Offset(x, 0f), Size(width, size.height), CornerRadius(4.dp.toPx()))
        }
    }
}

@Composable
internal fun MetroArtwork(art: Bitmap?, modifier: Modifier = Modifier) {
    if (art != null) {
        Image(remember(art) { art.asImageBitmap() }, null, modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Canvas(modifier) {
            val radius = size.minDimension / 2f
            drawCircle(Color(0xFF101B2B), radius)
            drawCircle(Color(0xFF33435A), radius * 0.76f, style = Stroke(radius * 0.02f))
            drawCircle(Color(0xFF33435A), radius * 0.58f, style = Stroke(radius * 0.02f))
            drawCircle(Color(0xFFE4573D), radius * 0.36f)
            drawCircle(Color(0xFF101B2B), radius * 0.06f)
        }
    }
}
