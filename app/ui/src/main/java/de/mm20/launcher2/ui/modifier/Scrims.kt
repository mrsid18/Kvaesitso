package de.mm20.launcher2.ui.modifier

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

private fun createColors(alpha: Float, steps: Int, reverse: Boolean = false): List<Color> {
    val interval = 1f / (steps - 1)
    return (0 until steps).map {
        val x = interval * if (reverse) (steps - 1 - it) else it
        val y = 1f - ((1 - alpha) * (1f - (x - 1f).pow(2)) + alpha)
        Color.Black.copy(alpha = y)
    }
}

private fun createColorSteps(
    height: Float,
    size: Float,
    steps: Int,
    reverse: Boolean = false
): List<Float> {
    val interval = 1f / (steps - 1)
    return (0 until steps).map {
        val x = interval * if (reverse) (steps - 1 - it) else it
        if (reverse) 1 - (x * size / height) else (x * size / height)
    }
}