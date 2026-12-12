package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.preferences.MetroTileSize
import kotlin.math.pow

internal data class TileSlot(val column: Int, val row: Int, val width: Int, val height: Int) {
    val bottom get() = row + height
}

internal fun packTiles(order: List<MetroTileSize>, columns: Int = 4): List<TileSlot> {
    require(columns > 0)
    val occupied = mutableListOf<BooleanArray>()
    return buildList {
        for (size in order) {
            val width = when (size) {
                MetroTileSize.Small -> 1
                MetroTileSize.Medium -> 2
                MetroTileSize.Wide -> columns
            }
            require(width <= columns)
            val height = if (size == MetroTileSize.Small) 1 else 2
            var row = 0
            while (true) {
                while (occupied.size < row + height) occupied.add(BooleanArray(columns))
                val column = (0..columns - width).firstOrNull { column ->
                    (row until row + height).all { y ->
                        (column until column + width).none { x -> occupied[y][x] }
                    }
                }
                if (column != null) {
                    for (y in row until row + height) {
                        for (x in column until column + width) occupied[y][x] = true
                    }
                    add(TileSlot(column, row, width, height))
                    break
                }
                row++
            }
        }
    }
}

internal data class MetroCorners(val topLeft: Int, val topRight: Int, val bottomRight: Int, val bottomLeft: Int)

internal fun tileCorners(slot: TileSlot, rows: Int, columns: Int = 4, radius: Int = 28): MetroCorners {
    val top = slot.row == 0
    val bottom = slot.bottom == rows
    val left = slot.column == 0
    val right = slot.column + slot.width == columns
    fun corner(outer: Boolean) = if (outer) radius else 6
    return MetroCorners(corner(top && left), corner(top && right), corner(bottom && right), corner(bottom && left))
}

internal enum class MetroSky(val ground: Int, private vararg val tiles: Int) {
    Dawn(0x081424, 0x17365F, 0x23507F, 0x346E9E, 0x8FB8CC, 0xBFD3D3, 0xF0D9B0, 0xF4BC86, 0xEE9A66),
    Day(0x06203A, 0x0B4F8C, 0x14609F, 0x1F70B0, 0x86BFE3, 0xA6D1EC, 0xC3E0F0, 0xD6E9E6, 0xD3E3BE),
    Dusk(0x0E0F22, 0x1D2145, 0x37305F, 0x5E3A6E, 0x8E4269, 0xB44655, 0xF08D5B, 0xF6AE69, 0xFBCF86),
    Night(0x060C18, 0x13233F, 0x182C4B, 0x1D3657, 0x234062, 0x2A4A6C, 0x315577, 0x396082, 0x426B8D);

    fun tileColor(row: Int): Int = tiles[row.coerceIn(0, tiles.lastIndex)]
}

internal fun skyAtHour(hour: Int): MetroSky = when (hour) {
    in 5..9 -> MetroSky.Dawn
    in 10..16 -> MetroSky.Day
    in 17..20 -> MetroSky.Dusk
    else -> MetroSky.Night
}

internal fun tileInk(rgb: Int): Int {
    fun channel(shift: Int): Double {
        val value = (rgb shr shift and 255) / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
    val luminance = 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    return if (luminance <= 0.2) 0xFFFFFF else 0x0B1726
}
