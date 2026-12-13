package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimalHoldLayoutTest {

    @Test
    fun `items go below the app`() {
        val layout = holdLayout(rowTop = 100f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 2)
        assertTrue(layout.below)
        assertEquals(100f, layout.nameTop)
        assertEquals(listOf(150f, 200f, 250f), layout.tops)
    }

    @Test
    fun `items go above an app at the bottom`() {
        val layout = holdLayout(rowTop = 950f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 2)
        assertFalse(layout.below)
        assertEquals(listOf(900f, 850f, 800f), layout.tops)
    }

    @Test
    fun `a row cut off at the top moves into view`() {
        assertEquals(0f, holdLayout(rowTop = -30f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 1).nameTop)
    }

    @Test
    fun `app info stays when not all shortcuts fit`() {
        val layout = holdLayout(rowTop = 50f, areaHeight = 200f, rowHeight = 50f, shortcuts = 5)
        assertEquals(1, layout.shortcuts)
        assertEquals(listOf(100f, 150f), layout.tops)
    }

    @Test
    fun `app info is there without shortcuts`() {
        val layout = holdLayout(rowTop = 100f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 0)
        assertEquals(0, layout.shortcuts)
        assertEquals(listOf(150f), layout.tops)
    }
}
