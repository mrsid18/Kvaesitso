package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroTileRulesTest {
    private val sheet = metroPack(MetroSheetSizes)

    @Test
    fun sheetPacksLikeTheDesign() {
        val at = sheet.map { Triple(it.size, it.x, it.y) }
        val m = MetroTileSize.Medium
        val s = MetroTileSize.Small
        assertEquals(
            listOf(
                Triple(m, 0, 0), Triple(s, 2, 0), Triple(s, 3, 0), Triple(s, 2, 1), Triple(s, 3, 1),
                Triple(m, 0, 2), Triple(m, 2, 2),
                Triple(m, 0, 4), Triple(m, 2, 4),
                Triple(m, 0, 6), Triple(s, 2, 6), Triple(s, 3, 6), Triple(s, 2, 7), Triple(s, 3, 7),
            ),
            at,
        )
        assertEquals(MetroSheetRows, metroRows(sheet))
    }

    @Test
    fun smallTilesFillHolesLeftBehind() {
        val packed = metroPack(listOf(MetroTileSize.Small, MetroTileSize.Wide, MetroTileSize.Small))
        assertEquals(MetroPlacement(MetroTileSize.Small, 1, 0), packed[2])
    }

    @Test
    fun onlyTheSheetsCornersAreRoundedWide() {
        val rows = metroRows(sheet)
        val first = sheet[0].sheetCorners(rows)
        assertTrue(first.topStart)
        assertFalse(first.topEnd)
        assertTrue(sheet[2].sheetCorners(rows).topEnd)
        assertTrue(sheet[9].sheetCorners(rows).bottomStart)
        assertTrue(sheet.last().sheetCorners(rows).bottomEnd)
        assertEquals(MetroCorners(false, false, false, false), sheet[MetroClockSlot].sheetCorners(rows))
    }

    @Test
    fun appsSkipTheClockAndTheWeather() {
        assertEquals(
            listOf(0, 1, 2, 3, 4, null, null, 5, 6, 7, 8, 9, 10, 11),
            MetroSheetSizes.indices.map(::metroAppPlace),
        )
        assertEquals(12, MetroSheetApps)
    }

    @Test
    fun mutedInkIsReadableOnEverySky() {
        fun contrast(a: Color, b: Color): Float {
            val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
            return (high + 0.05f) / (low + 0.05f)
        }
        for (sky in MetroSky.entries) for (fill in sky.steps) {
            val ratio = contrast(metroMutedInk(fill), fill)
            assertTrue("$sky $fill: $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun rowsShrinkToFitButNotBelowTheMinimum() {
        assertEquals(92f, metroRowPitch(900f, 8, 4f), 0f)
        assertEquals(84f, metroRowPitch(668f, 8, 4f), 0f)
        assertEquals(72f, metroRowPitch(400f, 8, 4f), 0f)
    }

    @Test
    fun bigTilesAreTheMediumOnesAroundTheClock() {
        assertEquals(listOf(0, 5, 6, 7), MetroBigAppPlaces)
    }

    @Test
    fun bestRankedAppsGetTheBigTiles() {
        val keys = (0 until 12).map { "app$it" }
        // app11 ranks best, then app10, app9, app8; the rest unranked
        val rank = mapOf("app11" to 0, "app10" to 1, "app9" to 2, "app8" to 3)
        val placed = metroRankTiles(keys, fixed = 0, rank = { rank[it] ?: Int.MAX_VALUE })
        assertEquals(listOf("app11", "app10", "app9", "app8"), MetroBigAppPlaces.map { placed[it] })
        // The others keep their order on the small tiles
        assertEquals(
            listOf("app0", "app1", "app2", "app3", "app4", "app5", "app6", "app7"),
            placed.indices.filter { it !in MetroBigAppPlaces }.map { placed[it] },
        )
    }

    @Test
    fun pinnedAppsKeepTheirPlaces() {
        val keys = listOf("pin", "a", "b", "c", "d", "e", "f", "g")
        val placed = metroRankTiles(keys, fixed = 1, rank = { if (it == "g") 0 else 1 })
        assertEquals("pin", placed[0])
        assertEquals("g", placed[5])
        assertEquals(keys.toSet(), placed.toSet())
    }

    @Test
    fun unfoldingStaysInsideTheSheet() {
        assertEquals(0, metroUnfoldRow(0, 4, 8))
        assertEquals(2, metroUnfoldRow(2, 4, 8))
        assertEquals(4, metroUnfoldRow(7, 4, 8))
    }
}
