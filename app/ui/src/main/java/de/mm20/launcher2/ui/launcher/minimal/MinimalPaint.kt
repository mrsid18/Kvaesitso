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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What a Minimal page is painted with. [colors] starts with the main one, their meaning depends on
 * [kind]. [x] and [y] place the sun, as fractions of the page.
 */
@Immutable
data class MinimalPaint(val kind: Kind, val colors: List<Color>, val x: Float = 0f, val y: Float = 0f) {
    enum class Kind {
        Flat,
        Horizon, // top, middle, bottom
        Bands, // top, bottom
        Sun, // sky, glow, disc
        Bloom, // base, then the three blooms from top to bottom
        Dunes, // sky, then the dunes from back to front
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
            val brush = Brush.radialGradient(
                0f to colors[2], 84f / 440f to colors[2],
                85f / 440f to colors[1], 1f to colors[0],
                center = Offset(size.width * p.x, size.height * p.y),
                radius = 440f * unit,
            )
            onDrawBehind { drawRect(brush) }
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
            onDrawBehind {
                drawRect(colors[0])
                dunes.forEachIndexed { i, path -> drawPath(path, colors[i + 1]) }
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
private val BloomCenters = listOf(Offset(0.18f, 0.12f), Offset(0.96f, 0.46f), Offset(0.22f, 0.92f))

private val DunePaths by lazy {
    listOf(
        "M0 250C90 190 190 210 260 262S350 300 390 276V844H0z",
        "M0 400C60 420 120 330 220 340S330 420 390 384V844H0z",
        "M0 520C110 450 180 560 270 540S360 470 390 486V844H0z",
        "M0 690C80 720 170 620 260 640S350 700 390 668V844H0z",
    ).map { PathParser().parsePathString(it).toPath() }
}
