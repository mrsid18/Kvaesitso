package de.mm20.launcher2.ui.launcher.pages.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class LensTest {
    private fun tops(count: Int, active: Int, height: Float = 700f) =
        lensTops(count, active, height, activeCell = 60f, minCell = 26f)

    private fun cells(t: FloatArray) = List(t.size - 1) { t[it + 1] - t[it] }

    @Test
    fun cellsSumToHeight() {
        for (count in listOf(2, 5, 17, 27)) for (k in 0 until count) {
            val t = tops(count, k)
            assertEquals(0f, t.first(), 0f)
            assertEquals(700f, t.last(), 0.001f)
            assertEquals(700f, cells(t).sum(), 0.01f)
        }
    }

    @Test
    fun noCellBelowMinimum() {
        for (k in 0 until 27) assertTrue(cells(tops(27, k)).all { it >= (700f - 60f) / 26 - 0.01f })
        for (k in 0 until 10) assertTrue(cells(tops(10, k)).all { it >= 26f - 0.001f })
    }

    @Test
    fun activeCellIsLargestAndTapersWithDistance() {
        val c = cells(tops(27, 13))
        assertEquals(60f, c[13], 0.001f)
        for (i in 0 until 12) assertTrue(c[i] <= c[i + 1] + 0.001f)
        for (i in 14 until 26) assertTrue(c[i] >= c[i + 1] - 0.001f)
    }

    @Test
    fun edgesWork() {
        assertEquals(60f, cells(tops(27, 0)).first(), 0.001f)
        assertEquals(60f, cells(tops(27, 26)).last(), 0.001f)
        assertEquals(700f, tops(27, 0).last(), 0.001f)
    }

    @Test
    fun singleLetterFillsHeight() {
        assertEquals(listOf(0f, 700f), tops(1, 0).toList())
        assertEquals(listOf(0f), lensTops(0, 0, 700f, 60f, 26f).toList().take(1))
    }

    @Test
    fun smallHeightStillFits() {
        val t = tops(27, 5, height = 300f)
        assertEquals(300f, t.last(), 0.01f)
        assertTrue(cells(t).all { it > 0f })
    }

    @Test
    fun letterAtIsLinearAndClamped() {
        assertEquals(0, letterAt(-5f, 700f, 27))
        assertEquals(26, letterAt(900f, 700f, 27))
        assertEquals(13, letterAt(350f, 700f, 27))
        assertEquals(-1, letterAt(10f, 700f, 0))
    }

    @Test
    fun listIsCenteredAndClamped() {
        assertEquals(250f - 54f, listTop(2, 54f, 250f, 700f), 0.001f)
        assertEquals(0f, listTop(2, 54f, 10f, 700f), 0f)
        assertEquals(700f - 108f, listTop(2, 54f, 690f, 700f), 0.001f)
        assertEquals(0f, listTop(40, 36f, 300f, 700f), 0f)
    }

    @Test
    fun rowAtFindsRow() {
        assertEquals(2, rowAt(120f, 0f, 54f, 5))
        assertEquals(-1, rowAt(300f, 0f, 54f, 5))
        assertEquals(3, rowAt(10f, 170f, 54f, 5))
    }

    @Test
    fun groupAtFindsGroup() {
        val starts = groupStarts(listOf(2, 1, 4))
        assertEquals(listOf(0, 2, 3, 7), starts.toList())
        assertEquals(listOf(0, 0, 1, 2, 2, 2, 2), List(7) { groupAt(starts, it) })
        assertEquals(0, groupAt(groupStarts(emptyList()), 0))
    }

    @Test
    fun anchorReachesBothEnds() {
        val max = 100 * 54f - 700f
        assertEquals(0, anchorRow(0f, 700f, 54f, 100))
        assertEquals(50, anchorRow(max / 2, 700f, 54f, 100))
        assertEquals(99, anchorRow(max, 700f, 54f, 100))
        assertEquals(0, anchorRow(0f, 700f, 54f, 3))
    }

    @Test
    fun edgePullOnlyNearEdges() {
        assertEquals(0f, edgePull(350f, 700f, 64f), 0f)
        assertEquals(-1f, edgePull(0f, 700f, 64f), 0f)
        assertEquals(1f, edgePull(700f, 700f, 64f), 0f)
        assertEquals(-0.25f, edgePull(32f, 700f, 64f), 0.001f)
    }

    @Test
    fun appsFlowIntoGridRows() {
        assertEquals(listOf(0, 0, 0, 1, 1, 1, 2), List(7) { gridRow(it, 3) })
        assertEquals(listOf(7, 3, 2, 1), listOf(1, 3, 5, 12).map { gridRows(7, it) })
        assertEquals(2, gridRows(6, 3))
        for (columns in listOf(1, 3, 5, 12)) assertEquals(0, gridRows(0, columns))
    }

    @Test
    fun gridRowHasLetterOfFirstAppAndLastRowOfLastApp() {
        val starts = groupStarts(listOf(2, 1, 4, 6, 1)) // 14 apps
        fun letters(columns: Int) = List(gridRows(14, columns)) { groupAtRow(starts, it, columns) }
        assertEquals(List(14) { groupAt(starts, it) }, letters(1))
        assertEquals(listOf(0, 2, 2, 3, 4), letters(3))
        assertEquals(listOf(0, 2, 4), letters(5))
        assertEquals(listOf(0, 4), letters(12))
        for (columns in listOf(1, 3, 5, 12)) assertEquals(0, groupAtRow(groupStarts(emptyList()), 0, columns))
    }

    @Test
    fun jumpPutsFirstRowOfLetterInReach() {
        val starts = groupStarts(listOf(20, 10, 1, 30)) // 61 apps
        fun jumps(columns: Int, center: Float) =
            List(4) { jumpScroll(starts, it, columns, row = 50, center = center, height = 200) }
        // Centred near the top, so a letter's first row starts the view, up to the end of the list
        assertEquals(listOf(0, 1000, 1500, 1550), jumps(1, 0f))
        assertEquals(listOf(0, 300, 500, 500), jumps(3, 0f))
        assertEquals(listOf(0, 200, 300, 300), jumps(5, 0f))
        assertEquals(listOf(0, 50, 100, 100), jumps(12, 0f))
        // Its one row of three columns centred at 125
        assertEquals(400, jumpScroll(starts, 2, 3, row = 50, center = 125f, height = 200))
    }

    @Test
    fun oneColumnJumpsLikeAList() {
        val sizes = listOf(3, 1, 12, 2)
        val starts = groupStarts(sizes)
        for (i in sizes.indices) for (center in listOf(10f, 300f, 690f)) {
            val top = listTop(sizes[i], 54f, center, 700f)
            val expected = (starts[i] * 54 - top.roundToInt()).coerceIn(0, 18 * 54 - 700)
            assertEquals(expected, jumpScroll(starts, i, 1, 54, center, 700))
        }
    }

    @Test
    fun jumpWithoutAppsStaysAtTop() {
        for (columns in listOf(1, 3, 5, 12)) {
            assertEquals(0, jumpScroll(groupStarts(emptyList()), 0, columns, 54, 300f, 700))
        }
    }
}
