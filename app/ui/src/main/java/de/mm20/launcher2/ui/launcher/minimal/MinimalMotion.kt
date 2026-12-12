package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.dp

/*
 * Motion of the Minimal screens, all specs in one place. Only transform and alpha animate, so
 * nothing here relayouts. Springs for what a finger drives, short ease-out tweens for the rest.
 */
internal object MinimalMotion {
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** Press in and out, thumb, lens. Critically damped: no overshoot, keeps velocity when retargeted. */
    val Snappy = spring<Float>(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)

    /** Slide onto a shortcut or app: settles in ~100 ms with about 1 % overshoot. */
    val Nudge = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
    val NudgeDistance = 7.dp

    const val PressScale = 0.97f
    const val HoldScale = 0.955f // what the press scale builds up to during the hold

    // Names leave faster than shortcuts arrive; leaving the hold is quicker than entering it.
    const val NamesOutMs = 90
    const val NamesInMs = 110
    const val ShortcutsInMs = 120
    const val ShortcutsOutMs = 70
    const val StaggerMs = 25 // per row of distance from the held one
    const val MaxStaggerMs = 60
    val ShortcutSlide = 12.dp

    const val SentenceMs = 200
    const val LabelMs = 120
    const val RevealMs = 150
    const val LetterMs = 110 // app names of a newly picked letter

    fun <T> out(ms: Int, delay: Int = 0) = tween<T>(ms, delay, EaseOut)

    /** Press/slide-over offset for [on], read in graphicsLayer only. */
    @Composable
    fun nudge(on: Boolean, distancePx: Float): State<Float> =
        animateFloatAsState(if (on) distancePx else 0f, Nudge, label = "nudge")
}

/** First appearance only, kept for the process so coming back from an app never replays it. */
internal var minimalIntroPlayed = false
