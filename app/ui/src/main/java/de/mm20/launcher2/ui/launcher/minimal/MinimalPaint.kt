package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What a Minimal page is painted with. [colors] starts with the main one, their meaning depends on
 * [kind]. [x] and [y] place the sun or the window, as fractions of the page. [rim] is a thin line around
 * the sun and on top of the dunes.
 */
@Immutable
data class MinimalPaint(
    val kind: Kind,
    val colors: List<Color>,
    val x: Float = 0f,
    val y: Float = 0f,
    val rim: Color = Color.Transparent,
) {
    enum class Kind {
        Flat,
        Horizon, // top, middle, bottom
        Bands, // top, bottom
        Sun, // sky, glow, disc
        Bloom, // base, then the three blooms from top to bottom
        Dunes, // sky, then the dunes from back to front
        Window, // wall, light on it
    }
}

/** Paints of another kind have nothing to blend, so those switch at once. */
internal fun lerpPaint(from: MinimalPaint, to: MinimalPaint, fraction: Float): MinimalPaint =
    if (from.kind != to.kind || fraction >= 1f) to
    else MinimalPaint(
        to.kind,
        from.colors.zip(to.colors) { a, b -> lerp(a, b, fraction) },
        lerp(from.x, to.x, fraction),
        lerp(from.y, to.y, fraction),
        lerp(from.rim, to.rim, fraction),
    )

/** [target], blended in over [ms] from whatever is shown when it changes. */
@Composable
internal fun animatePaintAsState(target: MinimalPaint, ms: Int): State<MinimalPaint> {
    val progress = remember { Animatable(1f) }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val shown = remember { derivedStateOf { lerpPaint(from, to, progress.value) } }
    LaunchedEffect(target) {
        if (target == to && progress.value == 1f) return@LaunchedEffect
        from = shown.value
        progress.snapTo(0f)
        to = target
        progress.animateTo(1f, MinimalMotion.out(ms))
    }
    return shown
}

internal fun Modifier.minimalBackground(tone: MinimalTone): Modifier = minimalBackground { tone.paint }

/** [paint] is read while drawing only, so animating it doesn't recompose. */
internal fun Modifier.minimalBackground(paint: () -> MinimalPaint): Modifier = drawWithCache {
    val p = paint()
    val colors = p.colors
    if (size.isEmpty()) return@drawWithCache onDrawBehind { }
    // Circles keep their share of the page on any shape of screen
    val unit = sqrt(size.width * size.height / (DesignWidth * DesignHeight))
    when (p.kind) {
        MinimalPaint.Kind.Flat -> onDrawBehind { drawRect(colors[0]) }

        MinimalPaint.Kind.Horizon -> {
            val brush = Brush.verticalGradient(0f to colors[0], 0.52f to colors[1], 1f to colors[2])
            onDrawBehind { drawRect(brush) }
        }

        MinimalPaint.Kind.Bands -> onDrawBehind {
            // Whole pixels, so no seams show between the bands
            fun edge(i: Int) = (size.height * i / BandCount).roundToInt().toFloat()
            for (i in 0 until BandCount) drawRect(
                mix(colors[0], colors[1], i / (BandCount - 1f)),
                topLeft = Offset(0f, edge(i)),
                size = Size(size.width, edge(i + 1) - edge(i)),
            )
        }

        MinimalPaint.Kind.Sun -> {
            val center = Offset(size.width * p.x, size.height * p.y)
            // With a rim it is an eclipse, whose glow stays closer
            val reach = lerp(440f, 320f, p.rim.alpha)
            val brush = Brush.radialGradient(
                0f to colors[2], SunRadius / reach to colors[2],
                (SunRadius + 1f) / reach to colors[1], 1f to colors[0],
                center = center,
                radius = reach * unit,
            )
            val radius = SunRadius * unit
            val corner = Offset(radius, radius)
            val rim = Brush.linearGradient(
                listOf(p.rim, p.rim.copy(alpha = p.rim.alpha * 0.15f)), center - corner, center + corner,
            )
            val stroke = Stroke((RimWidth * unit).coerceAtLeast(1f))
            onDrawBehind {
                drawRect(brush)
                if (p.rim.alpha > 0f) drawCircle(rim, radius, center, style = stroke)
            }
        }

        MinimalPaint.Kind.Bloom -> {
            val blooms = BloomCenters.mapIndexed { i, center ->
                val color = colors[i + 1]
                Brush.radialGradient(
                    0f to color, 1f to color.copy(alpha = 0f),
                    center = Offset(size.width * center.x, size.height * center.y),
                    radius = 330f * unit,
                )
            }
            onDrawBehind {
                drawRect(colors[0])
                for (i in blooms.indices.reversed()) drawRect(blooms[i])
            }
        }

        MinimalPaint.Kind.Dunes -> {
            val scale = Matrix().apply { scale(size.width / DesignWidth, size.height / DesignHeight) }
            val dunes = DunePaths.map { Path().apply { addPath(it); transform(scale) } }
            val ridges = RidgePaths.map { Path().apply { addPath(it); transform(scale) } }
            val stroke = Stroke((RimWidth * unit).coerceAtLeast(1f))
            onDrawBehind {
                drawRect(colors[0])
                dunes.forEachIndexed { i, path ->
                    drawPath(path, colors[i + 1])
                    // Fainter further down, where the names are
                    if (p.rim.alpha > 0f) drawPath(ridges[i], p.rim, alpha = 0.9f - 0.2f * i, style = stroke)
                }
            }
        }

        MinimalPaint.Kind.Window -> {
            val center = Offset(size.width * p.x, size.height * p.y)
            val half = WindowHeight / 2 * unit
            val brush = Brush.verticalGradient(
                listOf(colors[1], mix(colors[1], colors[0], 0.55f)), center.y - half, center.y + half,
            )
            // The light falls in from the other side as the day goes on
            val slant = (0.72f - p.x) * 3f
            val panes = Path().apply {
                for (row in 0 until 3) for (column in 0 until 2) {
                    val left = -WindowWidth / 2 + column * (PaneWidth + PaneGap)
                    val top = -WindowHeight / 2 + row * (PaneHeight + PaneGap)
                    fun corner(x: Float, y: Float) = center + Offset(x + slant * y, y) * unit
                    addPolygon(
                        listOf(
                            corner(left, top), corner(left + PaneWidth, top),
                            corner(left + PaneWidth, top + PaneHeight), corner(left, top + PaneHeight),
                        )
                    )
                }
            }
            onDrawBehind {
                drawRect(colors[0])
                drawPath(panes, brush)
            }
        }
    }
}

/** Plain sRGB steps; Compose's own lerp goes through Oklab. */
private fun mix(a: Color, b: Color, fraction: Float) = Color(
    lerp(a.red, b.red, fraction), lerp(a.green, b.green, fraction), lerp(a.blue, b.blue, fraction),
)

// The page the circles and dunes were drawn for
private const val DesignWidth = 390f
private const val DesignHeight = 844f

private const val BandCount = 8
private const val SunRadius = 84f
private const val RimWidth = 1.5f
private const val PaneWidth = 85f
private const val PaneHeight = 94f
private const val PaneGap = 9f
private const val WindowWidth = 2 * PaneWidth + PaneGap
private const val WindowHeight = 3 * PaneHeight + 2 * PaneGap

private val BloomCenters = listOf(Offset(0.18f, 0.12f), Offset(0.96f, 0.46f), Offset(0.22f, 0.92f))

private fun Path.addPolygon(points: List<Offset>) {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
    close()
}

private val Ridges =
    listOf(
        "M0 250C90 190 190 210 260 262S350 300 390 276",
        "M0 400C60 420 120 330 220 340S330 420 390 384",
        "M0 520C110 450 180 560 270 540S360 470 390 486",
        "M0 690C80 720 170 620 260 640S350 700 390 668",
    )
private val RidgePaths by lazy { Ridges.map { PathParser().parsePathString(it).toPath() } }
private val DunePaths by lazy { Ridges.map { PathParser().parsePathString(it + "V844H0z").toPath() } }
