package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FloatAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFloatAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.flow.first
import kotlin.math.abs

internal object MetroMotion {
    private const val LayoutMillis = 260
    private const val PressMillis = 100
    private const val SkyMillis = 400
    private const val ProgressMillis = 160
    private const val ArrivalMillis = 100
    private val LayoutEasing = CubicBezierEasing(.2f, .8f, .2f, 1f)

    const val PressScale = .975f
    const val TiltDegrees = 2.8f // Combined diagonally, just under four degrees.
    const val EditScale = .95f
    const val LiftScale = 1.04f
    const val PageTravel = 24

    fun <T> layout() = reversible.asFiniteSpec<T>()
    fun <T> press() = pressCurve.asFiniteSpec<T>()
    fun <T> sky() = skyCurve.asFiniteSpec<T>()
    fun <T> progress() = progressCurve.asFiniteSpec<T>()
    fun <T> finger(threshold: T? = null) = spring(
        dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1600f, visibilityThreshold = threshold,
    )

    fun entry(row: Int, rows: Int) = tween<Float>(ArrivalMillis, metroStaggerDelay(row, rows, 24, 192, ArrivalMillis), LayoutEasing)
    fun add(index: Int, count: Int) = tween<Float>(ArrivalMillis, metroStaggerDelay(index, count, 30, 200, ArrivalMillis), LayoutEasing)
    fun layoutFraction(time: Float) = LayoutEasing.transform(time.coerceIn(0f, 1f))

    private val pressCurve = reversibleTween(PressMillis, FastOutSlowInEasing, 0f)
    private val skyCurve = reversibleTween(SkyMillis, FastOutSlowInEasing, 0f)
    private val progressCurve = reversibleTween(ProgressMillis, LinearEasing, 1f)
    val reversible = reversibleTween(LayoutMillis, LayoutEasing, 4f)
    val unfoldTimeline = reversibleTween(LayoutMillis, LinearEasing, 1f)

    private fun <T> FloatAnimationSpec.asFiniteSpec() = object : FiniteAnimationSpec<T> {
        override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<T, V>) = VectorizedFloatAnimationSpec<V>(this@asFiniteSpec)
    }

    // A normal trip uses the layout curve. A reversal also carries the incoming tangent
    // for the first part of the trip rather than instantly changing direction.
    private fun reversibleTween(duration: Int, easing: Easing, initialSlope: Float): FloatAnimationSpec = object : FloatAnimationSpec {
        private val nanos = duration * 1_000_000L
        private val seconds = duration / 1000f

        override fun getDurationNanos(initialValue: Float, targetValue: Float, initialVelocity: Float) = nanos

        override fun getValueFromNanos(playTimeNanos: Long, initialValue: Float, targetValue: Float, initialVelocity: Float): Float {
            val t = (playTimeNanos.toFloat() / nanos).coerceIn(0f, 1f)
            val remaining = 1f - t
            val carry = if (abs(initialVelocity) < .001f) 0f else initialVelocity * seconds - initialSlope * (targetValue - initialValue)
            return initialValue + (targetValue - initialValue) * easing.transform(t) +
                carry * t * remaining * remaining * remaining * remaining * remaining
        }

        override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: Float, targetValue: Float, initialVelocity: Float): Float {
            if (playTimeNanos == 0L) return initialVelocity
            val before = (playTimeNanos - 100_000L).coerceAtLeast(0L)
            return (getValueFromNanos(playTimeNanos, initialValue, targetValue, initialVelocity) -
                getValueFromNanos(before, initialValue, targetValue, initialVelocity)) * 1e9f / (playTimeNanos - before)
        }

        override fun getEndVelocity(initialValue: Float, targetValue: Float, initialVelocity: Float) = 0f
    }
}

@Composable
internal fun metroAnimationScale(): () -> Float {
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    return remember(scale) { { scale?.scaleFactor ?: 1f } }
}

// The payload stays drawn during exit, but only the current target may take input.
@Composable
internal fun <T : Any> rememberMetroReveal(
    target: T?,
    spec: FloatAnimationSpec = MetroMotion.reversible,
): Pair<T?, State<Float>> {
    var reveal by remember { mutableStateOf(MetroReveal<T>()) }
    if (target != reveal.target) SideEffect { reveal = reveal.retarget(target) }
    val progress = animateFloatAsState(if (target == null) 0f else 1f, spec, label = "Metro reveal")
    LaunchedEffect(target == null) {
        if (target == null) {
            snapshotFlow { progress.value }.first { it == 0f }
            reveal = reveal.settle()
        }
    }
    return (target ?: reveal.drawn) to progress
}
