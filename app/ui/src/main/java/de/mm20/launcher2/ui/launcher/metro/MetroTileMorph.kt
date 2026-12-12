package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal val LocalMetroPanelInteractive = compositionLocalOf { true }

@Composable
internal fun MetroTileMorph(
    closed: MetroTileRect,
    opened: MetroTileRect?,
    corners: MetroCorners,
    progress: State<Float>,
    background: State<Color>,
    interactive: Boolean,
    face: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    Layout(content = {
        if (opened != null) {
            Box(Modifier.graphicsLayer {
                shape = MetroMorphShape(closed, corners, MetroMotion.layoutFraction(progress.value))
                clip = true
            }.drawBehind { drawRect(background.value) }) {
                Box(Modifier.graphicsLayer { alpha = metroOpenAlpha(progress.value) }
                    .then(if (interactive) Modifier else Modifier.clearAndSetSemantics { hideFromAccessibility() })) { panel() }
            }
        }
        Box(if (opened == null) Modifier else Modifier.graphicsLayer { alpha = metroClosedAlpha(progress.value) }) { face() }
    }) { children, constraints ->
        // Both faces are measured at their own size. Only panel placement and its outline move.
        val detail = opened?.let {
            children[0].measure(Constraints.fixed((it.right - it.left).roundToInt(), (it.bottom - it.top).roundToInt()))
        }
        val tile = children.last().measure(constraints)
        layout(tile.width, tile.height) {
            if (opened != null && detail != null) {
                val p = MetroMotion.layoutFraction(progress.value)
                detail.place(
                    mix(closed.right - opened.right, 0f, p).roundToInt() + (opened.left - closed.left).roundToInt(),
                    mix(0f, opened.top - closed.top, p).roundToInt(),
                )
            }
            tile.place(0, 0)
        }
    }
}

private fun mix(from: Float, to: Float, amount: Float) = from + (to - from) * amount

private data class MetroMorphShape(val closed: MetroTileRect, val corners: MetroCorners, val fraction: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = mix(closed.right - closed.left, size.width, fraction)
        val height = mix(closed.bottom - closed.top, size.height, fraction)
        fun radius(from: Int) = CornerRadius(with(density) { mix(from.toFloat(), 28f, fraction).dp.toPx() })
        return Outline.Rounded(RoundRect(Rect(size.width - width, 0f, size.width, height),
            radius(corners.topLeft), radius(corners.topRight), radius(corners.bottomRight), radius(corners.bottomLeft)))
    }
}
