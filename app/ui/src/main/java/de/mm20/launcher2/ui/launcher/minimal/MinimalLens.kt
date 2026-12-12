package de.mm20.launcher2.ui.launcher.minimal

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Pure layout maths of the Minimal all apps screen. Everything is unit-agnostic: pass px or dp,
 * as long as it is the same for all arguments of one call.
 */

/**
 * Cell edges of a column of [count] letters in [height], with the [active] letter enlarged and its
 * neighbours tapering off. Cell i spans `tops[i]` until `tops[i + 1]`, so the result has
 * `count + 1` entries, starts at 0 and ends at [height]. No cell gets smaller than [minCell]
 * (less only when [height] is too small for that, then all share what is left).
 */
internal fun lensTops(
    count: Int,
    active: Int,
    height: Float,
    activeCell: Float,
    minCell: Float,
): FloatArray {
    val tops = FloatArray(count + 1)
    if (count == 0) return tops
    tops[count] = height
    if (count == 1) return tops

    val k = active.coerceIn(0, count - 1)
    val cell = min(minCell, max(0f, (height - activeCell) / (count - 1)))
    val big = min(activeCell, height - (count - 1) * cell)
    val center = max(
        big / 2 + k * cell,
        min((k + 0.5f) / count * height, height - big / 2 - (count - 1 - k) * cell),
    )

    // Cells above and below the active one share the remaining space, weighted by distance
    fun side(from: Int, to: Int, space: Float) {
        var total = 0f
        for (i in from until to) total += weight(abs(i - k))
        val n = to - from
        val proportional = n > 0 && space * weight(max(abs(from - k), abs(to - 1 - k))) / total >= cell
        for (i in from until to) {
            val w = weight(abs(i - k))
            tops[i + 1] = if (proportional) space * w / total else cell + (space - cell * n) * w / total
        }
    }
    // Store heights first, accumulate afterwards
    side(0, k, center - big / 2)
    tops[k + 1] = big
    side(k + 1, count, height - center - big / 2)
    var y = 0f
    for (i in 0 until count) {
        val h = tops[i + 1]
        tops[i] = y
        y += h
    }
    tops[count] = height
    return tops
}

private fun weight(distance: Int) = 1f + 0.6f * exp(-(distance - 1) / 1.6f)

/** Text size of a letter in a cell of height [cell]; the active one is [active]. */
internal fun lensTextSize(cell: Float, isActive: Boolean, active: Float = 58f): Float =
    if (isActive) active else (cell * 0.66f).coerceIn(17f, 28f)

/** Letter at finger position [y]. Plain linear, so it stays stable while the lens moves. */
internal fun letterAt(y: Float, height: Float, count: Int): Int =
    if (count <= 0 || height <= 0f) -1 else floor(y / height * count).toInt().coerceIn(0, count - 1)

/** Row height for [count] app rows in [available] space, shrinking from [max] to [min]. */
internal fun rowHeight(count: Int, available: Float, max: Float = 54f, min: Float = 36f): Float =
    if (count <= 0) max else (available / count).coerceIn(min, max)

/** Top of the app list: centred on [center], clamped so it stays inside [available]. */
internal fun listTop(count: Int, row: Float, center: Float, available: Float): Float =
    (center - count * row / 2).coerceAtMost(available - count * row).coerceAtLeast(0f)

/** Scroll offset for a finger at [y] while sliding over a list that scrolls up to [maxScroll]. */
internal fun slideScroll(y: Float, height: Float, maxScroll: Float): Float =
    if (height <= 0f) 0f else (y / height * maxScroll).coerceIn(0f, max(0f, maxScroll))

/** Row under [y], or -1. */
internal fun rowAt(y: Float, scroll: Float, top: Float, row: Float, count: Int): Int {
    val i = floor((y + scroll - top) / row).toInt()
    return if (i in 0 until count) i else -1
}
