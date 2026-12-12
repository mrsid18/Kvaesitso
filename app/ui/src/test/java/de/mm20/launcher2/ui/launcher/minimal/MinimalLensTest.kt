package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimalLensTest {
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
}
