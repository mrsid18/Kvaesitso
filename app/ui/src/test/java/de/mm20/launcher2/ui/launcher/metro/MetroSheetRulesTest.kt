package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.preferences.MetroTileSize.Medium
import de.mm20.launcher2.preferences.MetroTileSize.Small
import de.mm20.launcher2.preferences.MetroTileSize.Wide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MetroSheetRulesTest {
    @Test fun backfillsGapsLeftByLargerTiles() {
        assertEquals(
            listOf(TileSlot(0, 0, 1, 1), TileSlot(0, 1, 4, 2), TileSlot(1, 0, 1, 1), TileSlot(0, 3, 2, 2), TileSlot(2, 0, 1, 1)),
            packTiles(listOf(Small, Wide, Small, Medium, Small)),
        )
    }

    @Test fun randomPackingNeverOverlapsOrMovesEarlierTiles() {
        val random = Random(71)
        repeat(100) {
            val sizes = List(40) { MetroTileSize.entries.random(random) }
            val slots = packTiles(sizes)
            assertEquals(packTiles(sizes.take(17)), slots.take(17))
            val cells = mutableSetOf<Pair<Int, Int>>()
            slots.forEach { slot ->
                assertTrue(slot.column >= 0 && slot.column + slot.width <= 4 && slot.row >= 0)
                for (column in slot.column until slot.column + slot.width) {
                    for (row in slot.row until slot.bottom) assertTrue(cells.add(column to row))
                }
            }
        }
    }

    @Test fun onlySheetCornersReceiveLargerRadii() {
        assertEquals(MetroCorners(28, 28, 6, 6), tileCorners(TileSlot(0, 0, 4, 2), rows = 8))
        assertEquals(MetroCorners(6, 6, 6, 28), tileCorners(TileSlot(0, 6, 2, 2), rows = 8))
        assertEquals(MetroCorners(6, 6, 28, 6), tileCorners(TileSlot(3, 7, 1, 1), rows = 8))
        assertEquals(MetroCorners(6, 6, 6, 6), tileCorners(TileSlot(3, 3, 1, 1), rows = 8))
    }

    @Test fun inkSwitchesAtPointTwoRelativeLuminance() {
        assertEquals(0xFFFFFF, tileInk(0x7B7B7B))
        assertEquals(0x0B1726, tileInk(0x7C7C7C))
        assertEquals(0xFFFFFF, tileInk(0x0000FF))
        assertEquals(0x0B1726, tileInk(0x00FF00))
    }

    @Test fun skyChangesAtLocalBoundariesAndClampsExtraRows() {
        assertEquals(
            listOf(MetroSky.Night, MetroSky.Dawn, MetroSky.Dawn, MetroSky.Day, MetroSky.Day, MetroSky.Dusk, MetroSky.Dusk, MetroSky.Night),
            listOf(4, 5, 9, 10, 16, 17, 20, 21).map(::skyAtHour),
        )
        assertEquals(0x17365F, MetroSky.Dawn.tileColor(0))
        assertEquals(0xEE9A66, MetroSky.Dawn.tileColor(99))
    }
}
