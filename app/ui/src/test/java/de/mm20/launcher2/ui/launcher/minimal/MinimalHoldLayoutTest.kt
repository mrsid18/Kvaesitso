package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimalHoldLayoutTest {

    @Test
    fun `items go below the app`() {
        val layout = holdLayout(rowTop = 100f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 2, actions = 3)
        assertTrue(layout.below)
        assertEquals(100f, layout.nameTop)
        assertEquals(listOf(150f, 200f, 250f, 300f, 350f), layout.tops)
    }

    @Test
    fun `items go above an app at the bottom`() {
        val layout = holdLayout(rowTop = 950f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 2, actions = 3)
        assertFalse(layout.below)
        assertEquals(listOf(900f, 850f, 800f, 750f, 700f), layout.tops)
    }

    @Test
    fun `a row cut off at the top moves into view`() {
        assertEquals(0f, holdLayout(rowTop = -30f, areaHeight = 1000f, rowHeight = 50f, shortcuts = 1, actions = 3).nameTop)
    }

    @Test
    fun `shortcuts give way to all four actions below the name`() {
        val layout = holdLayout(50f, 350f, 50f, shortcuts = 4, actions = 4)
        assertEquals(1, layout.shortcuts)
        assertEquals(listOf(100f, 150f, 200f, 250f, 300f), layout.tops)
    }

    @Test
    fun `only actions fit above the name`() {
        val layout = holdLayout(200f, 300f, 50f, shortcuts = 3, actions = 4)
        assertEquals(0, layout.shortcuts)
        assertEquals(listOf(150f, 100f, 50f, 0f), layout.tops)
    }

    @Test
    fun `name shifts just enough when neither side fits the actions`() {
        val layout = holdLayout(100f, 250f, 50f, shortcuts = 0, actions = 3)
        assertEquals(50f, layout.nameTop)
        assertEquals(listOf(100f, 150f, 200f), layout.tops)
    }
}
