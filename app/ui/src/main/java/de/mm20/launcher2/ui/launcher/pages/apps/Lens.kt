package de.mm20.launcher2.ui.launcher.pages.apps

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Pure layout maths of the all apps screen. Everything is unit-agnostic: pass px or dp,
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

/** Top of [count] rows centred on [center], clamped so they stay inside [available]. */
internal fun listTop(count: Int, row: Float, center: Float, available: Float): Float =
    (center - count * row / 2).coerceAtMost(available - count * row).coerceAtLeast(0f)

/** First row of every group, followed by the total number of rows. */
internal fun groupStarts(sizes: List<Int>): IntArray = sizes.runningFold(0, Int::plus).toIntArray()

/** Group that holds [row], for the [starts] of [groupStarts]. */
internal fun groupAt(starts: IntArray, row: Int): Int {
    val i = starts.binarySearch(row)
    return (if (i >= 0) i else -i - 2).coerceIn(0, max(0, starts.size - 2))
}

/**
 * Row that stands for the whole view at [scroll]. It moves from the top of the view to the bottom
 * as the list is scrolled through, so the first and the last row both get their turn.
 */
internal fun anchorRow(scroll: Float, height: Float, row: Float, count: Int): Int {
    if (count <= 0) return 0
    val maxScroll = count * row - height
    val line = if (maxScroll <= 0f) 0f else scroll / maxScroll * height
    return floor((scroll + line) / row).toInt().coerceIn(0, count - 1)
}

/** Row of the app at [index], with [columns] apps next to each other. A list has one column. */
internal fun gridRow(index: Int, columns: Int): Int = index / columns

/** Rows that [count] apps take, the last one may be partial. */
internal fun gridRows(count: Int, columns: Int): Int = (count + columns - 1) / columns

/** Group that stands for [row]: that of its first app, or of the very last app in the last row. */
internal fun groupAtRow(starts: IntArray, row: Int, columns: Int): Int {
    val count = starts.last()
    return groupAt(starts, if (row >= gridRows(count, columns) - 1) count - 1 else row * columns)
}

/** Scroll that puts the rows of [group] next to [center], as far as the ends of the list allow. */
internal fun jumpScroll(starts: IntArray, group: Int, columns: Int, row: Int, center: Float, height: Int): Int {
    if (group !in 0 until starts.size - 1) return 0
    val first = gridRow(starts[group], columns)
    val rows = gridRow(starts[group + 1] - 1, columns) - first + 1
    val top = listTop(rows, row.toFloat(), center, height.toFloat())
    val max = (gridRows(starts.last(), columns) * row - height).coerceAtLeast(0)
    return (first * row - top.roundToInt()).coerceIn(0, max)
}

/** How hard a finger at [y] pulls the list: 0 in the middle, up to -1 and 1 within [zone] of an edge. */
internal fun edgePull(y: Float, height: Float, zone: Float): Float {
    val up = ((zone - y) / zone).coerceIn(0f, 1f)
    val down = ((y - height + zone) / zone).coerceIn(0f, 1f)
    return down * down - up * up
}

/** Row under [y], or -1. */
internal fun rowAt(y: Float, scroll: Float, row: Float, count: Int): Int {
    val i = floor((y + scroll) / row).toInt()
    return if (i in 0 until count) i else -1
}
