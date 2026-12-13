package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.launcher.minimal.MinimalMotion.out

internal val IconBarHeight = 48.dp

/** Between the rows and the icon bar, on home and People alike, so that names stay put between the two. */
internal val StripHeight = 72.dp

/** Line icons on a 24 x 24 grid. Drawn here rather than as resources, as their weight says what is on. */
internal object MinimalIcons {
    const val Search = "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14z M16 16l5 5"
    const val AllApps = "M4 6h16 M4 12h16 M4 18h10"
    const val Keypad = "M5 5v.1 M12 5v.1 M19 5v.1 M5 12v.1 M12 12v.1 M19 12v.1 M5 19v.1 M12 19v.1 M19 19v.1"
    const val Flashlight = "M8 2h8v4l-2 4v12h-4V10L8 6z M8 6h8 M12 13v2"
    const val Quiet = "M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z"
    const val Play = "M8 5l11 7-11 7z"
    const val Pause = "M8 5v14 M16 5v14"
    const val Next = "M6 5l9 7-9 7z M18 5v14"
    const val Box = "M4 4h16v16H4z"
    const val Ticked = "M4 4h16v16H4z M8 12l3 3 5-6"
    const val Note = "M4 20l1-5L16 4l4 4L9 19z"
}

/** An icon of the bar. [on] is null for those that open something instead of switching it. */
internal class BarItem(
    val label: String,
    val path: String,
    val weight: Float = 2.25f,
    val on: Boolean? = null,
    val onClick: () -> Unit,
)

/**
 * Icons from edge to edge at the bottom of a page. Each takes touches halfway to the next one, so that
 * they are easy to hit. The outer ones hang out by their padding, which lines them up with the text above.
 */
@Composable
internal fun MinimalIconBar(items: List<BarItem>, tone: MinimalTone, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(IconBarHeight)) {
        val width = maxWidth + 24.dp
        val gap = (width - 48.dp) / (items.size - 1).coerceAtLeast(1)
        Row(Modifier.requiredWidth(width)) {
            items.forEachIndexed { i, item ->
                val source = remember { MutableInteractionSource() }
                val edge = i == 0 || i == items.lastIndex
                Box(
                    Modifier
                        .width(if (edge) 24.dp + gap / 2 else gap)
                        .fillMaxHeight()
                        .then(
                            if (item.on == null) Modifier.clickable(source, null, role = Role.Button, onClick = item.onClick)
                            else Modifier.toggleable(item.on, source, null, role = Role.Switch) { item.onClick() }
                        )
                        .semantics { contentDescription = item.label },
                    contentAlignment = when (i) {
                        0 -> Alignment.CenterStart
                        items.lastIndex -> Alignment.CenterEnd
                        else -> Alignment.Center
                    },
                ) {
                    val color by animateColorAsState(if (item.on == false) tone.muted else tone.ink, out(150), label = "icon")
                    Box(
                        Modifier.size(48.dp).indication(source, ripple(bounded = false, radius = 24.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        LineIcon(item.path, color, when (item.on) { null -> item.weight; true -> 2.5f; false -> 1.75f })
                        if (item.on == true) Spacer(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 4.dp)
                                .size(16.dp, 3.dp)
                                .background(color, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}

/** One of [MinimalIcons], 24 dp large. */
@Composable
internal fun LineIcon(path: String, color: Color, weight: Float, modifier: Modifier = Modifier) {
    val shape = remember(path) { PathParser().parsePathString(path).toPath() }
    Spacer(
        modifier.size(24.dp).drawWithCache {
            val stroke = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind { scale(size.width / 24f, Offset.Zero) { drawPath(shape, color, style = stroke) } }
        }
    )
}
