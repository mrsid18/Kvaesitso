package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** The sheet is this many small tiles wide. A wide tile spans all of them. */
internal const val MetroColumns = 4

/** A sheet has at least this many rows, so that it always reads as one piece that fills the screen. */
internal const val MetroSheetRows = 8

/** Sizes in small tiles. */
internal enum class MetroTileSize(val width: Int, val height: Int) {
    Small(1, 1),
    Medium(2, 2),
    Wide(4, 2),
}

/** Where a tile sits, in small tiles from the top left. */
internal data class MetroPlacement(val size: MetroTileSize, val x: Int, val y: Int) {
    val right: Int get() = x + size.width
    val bottom: Int get() = y + size.height
}

/**
 * What the home sheet holds, in order: a medium app with four small ones, the clock and the weather, two medium
 * apps, and again a medium one with four small ones. Packed, that fills [MetroSheetRows] rows exactly.
 */
internal val MetroSheetSizes: List<MetroTileSize> = run {
    val s = MetroTileSize.Small
    val m = MetroTileSize.Medium
    listOf(m, s, s, s, s, m, m, m, m, m, s, s, s, s)
}

/** The places of the clock and the weather in [MetroSheetSizes]. All others are apps. */
internal const val MetroClockSlot = 5
internal const val MetroWeatherSlot = 6

/** Which app of the list is on the tile at [slot], or null for the clock and the weather. */
internal fun metroAppPlace(slot: Int): Int? = when {
    slot < MetroClockSlot -> slot
    slot > MetroWeatherSlot -> slot - 2
    else -> null
}

/** How many apps the sheet shows */
internal val MetroSheetApps: Int = MetroSheetSizes.indices.count { metroAppPlace(it) != null }

/** The places in the list of apps whose tiles are bigger than small, top to bottom. */
internal val MetroBigAppPlaces: List<Int> = MetroSheetSizes.indices
    .filter { MetroSheetSizes[it] != MetroTileSize.Small }
    .mapNotNull(::metroAppPlace)

/** Text on [fill] that steps back a little behind [metroInk]. On a translucent fill it stays translucent. */
internal fun metroMutedInk(fill: Color): Color =
    if (fill.alpha < 1f) metroInk(fill).copy(alpha = 0.92f)
    else metroInk(fill).copy(alpha = 0.9f).compositeOver(fill)

/**
 * Puts the apps of [keys] on the tiles so that the best ranked get the big ones, the big ones going
 * top to bottom. The first [fixed] keep their places, they are pinned. [rank] is lower for better
 * apps; apps of the same rank keep their order.
 */
internal fun metroRankTiles(
    keys: List<String>,
    fixed: Int,
    rank: (String) -> Int,
    big: List<Int> = MetroBigAppPlaces,
): List<String> {
    val kept = fixed.coerceIn(0, keys.size)
    val movable = keys.drop(kept).sortedBy(rank)
    val free = (kept until keys.size).sortedBy { if (it in big) 0 else 1 }
    val result = keys.toMutableList()
    free.forEachIndexed { i, place -> result[place] = movable[i] }
    return result
}

/**
 * Packs tiles of [sizes] in order: each goes into the first spot where it fits, scanning rows top to
 * bottom and each row left to right, so later small tiles fill holes that bigger ones left.
 */
internal fun metroPack(sizes: List<MetroTileSize>): List<MetroPlacement> {
    val used = HashSet<Long>()
    fun cell(x: Int, y: Int) = (y.toLong() shl 8) or x.toLong()
    fun fits(x: Int, y: Int, size: MetroTileSize) =
        (x until x + size.width).all { a -> (y until y + size.height).none { b -> cell(a, b) in used } }
    return sizes.map { size ->
        val placement = generateSequence(0) { it + 1 }.firstNotNullOf { y ->
            (0..MetroColumns - size.width).firstOrNull { x -> fits(x, y, size) }?.let { x -> MetroPlacement(size, x, y) }
        }
        for (a in placement.x until placement.right) for (b in placement.y until placement.bottom) used += cell(a, b)
        placement
    }
}

/** How many rows the sheet of [placements] has. */
internal fun metroRows(placements: List<MetroPlacement>): Int =
    maxOf(MetroSheetRows, placements.maxOfOrNull { it.bottom } ?: 0)

/** Which corners of a tile are also corners of the whole sheet. Those are rounded wide, the others barely. */
internal data class MetroCorners(val topStart: Boolean, val topEnd: Boolean, val bottomEnd: Boolean, val bottomStart: Boolean)

internal fun MetroPlacement.sheetCorners(rows: Int) = MetroCorners(
    topStart = x == 0 && y == 0,
    topEnd = right == MetroColumns && y == 0,
    bottomEnd = right == MetroColumns && bottom == rows,
    bottomStart = x == 0 && bottom == rows,
)

/**
 * The height of a row with its gap, in dp, for a sheet of [rows] rows in [available] dp: 92 where they
 * fit, less so that they do, but never below 72; then the sheet scrolls.
 */
internal fun metroRowPitch(available: Float, rows: Int, gap: Float): Float =
    ((available + gap) / rows).coerceIn(72f, 92f)

/**
 * Where a tile in [row] unfolds to, as the row its top lands on: over its own row, moved up as far as it
 * needs to fit [height] rows into the sheet of [rows].
 */
internal fun metroUnfoldRow(row: Int, height: Int, rows: Int): Int = row.coerceAtMost(rows - height).coerceAtLeast(0)
