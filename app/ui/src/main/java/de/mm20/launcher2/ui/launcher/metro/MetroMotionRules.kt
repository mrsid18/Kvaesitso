package de.mm20.launcher2.ui.launcher.metro

internal fun metroStaggerDelay(index: Int, count: Int, step: Int, total: Int, fade: Int): Int {
    if (count <= 1) return 0
    val position = index.coerceIn(0, count - 1).toLong()
    return minOf(position * step, position * (total - fade).coerceAtLeast(0) / (count - 1)).toInt()
}

internal fun metroClosedAlpha(progress: Float) = (1f - progress * 3f).coerceIn(0f, 1f)
internal fun metroOpenAlpha(progress: Float) = (progress * 2f - 1f).coerceIn(0f, 1f)

internal fun metroTilt(position: Float, length: Float): Float =
    if (length <= 0f || !position.isFinite()) 0f else (2f * position / length - 1f).coerceIn(-1f, 1f)

// Compose scales the clock; direct manipulation and platform transitions also need a no-motion path.
internal fun metroMotionEnabled(scale: Float) = scale.isFinite() && scale > 0f

internal data class MetroReveal<T : Any>(val target: T? = null, val drawn: T? = target) {
    fun retarget(value: T?) = MetroReveal(value, value ?: drawn)
    fun settle() = MetroReveal(target)
}
