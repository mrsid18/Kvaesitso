package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import de.mm20.launcher2.preferences.MetroLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroSkyTest {
    @Test
    fun skyFollowsTheHour() {
        assertEquals(MetroSky.Night, metroSkyAt(4))
        assertEquals(MetroSky.Dawn, metroSkyAt(5))
        assertEquals(MetroSky.Dawn, metroSkyAt(9))
        assertEquals(MetroSky.Day, metroSkyAt(10))
        assertEquals(MetroSky.Day, metroSkyAt(16))
        assertEquals(MetroSky.Dusk, metroSkyAt(17))
        assertEquals(MetroSky.Dusk, metroSkyAt(20))
        assertEquals(MetroSky.Night, metroSkyAt(21))
        assertEquals(MetroSky.Night, metroSkyAt(0))
    }

    @Test
    fun rowsPastTheLastStepKeepIt() {
        assertEquals(MetroSky.Day.steps.last(), MetroSky.Day.row(12))
        assertEquals(MetroSky.Day.steps.first(), MetroSky.Day.row(-1))
    }

    @Test
    fun inkIsWhiteOnDarkStepsAndBlueOnLightOnes() {
        // As in the design: the top of every sky is dark, Dawn's sand and Day's light blue are light
        for (sky in MetroSky.entries) assertEquals(Color.White, metroInk(sky.row(0)))
        assertEquals(MetroInkDark, metroInk(MetroSky.Dawn.row(5)))
        assertEquals(MetroInkDark, metroInk(MetroSky.Day.row(3)))
        assertEquals(Color.White, metroInk(MetroSky.Night.row(7)))
    }

    @Test
    fun skyLookKeepsItsColors() {
        for (sky in MetroSky.entries) {
            val palette = metroPalette(MetroLook.Sky, sky)
            assertEquals(MetroPalette(sky.steps, sky.ground, MetroMuted, MetroControl), palette)
            for (fill in palette.steps) {
                assertEquals(fill, metroSolid(fill))
                assertEquals(metroInk(fill).copy(alpha = 0.9f).compositeOver(fill), metroMutedInk(fill))
            }
        }
    }

    @Test
    fun textIsReadableInEveryLook() {
        for (look in MetroLook.entries) for (sky in MetroSky.entries) for (wallpaper in listOf(Color.Black, Color.White)) {
            val palette = metroPalette(look, sky)
            val ground = palette.ground.compositeOver(wallpaper)
            val where = "$look $sky on $wallpaper"
            assertReadable(Color.White, ground, "ink on the ground, $where")
            assertReadable(palette.muted, ground, "muted on the ground, $where")
            assertReadable(Color.White, palette.control.compositeOver(ground), "bar, $where")
            palette.steps.forEachIndexed { row, fill ->
                val tile = fill.compositeOver(ground)
                assertReadable(metroInk(fill), tile, "ink, row $row, $where")
                assertReadable(metroMutedInk(fill), tile, "muted ink, row $row, $where")
                assertReadable(metroInk(fill), metroSolid(fill), "ink on a held tile, row $row, $where")
            }
        }
    }

    private fun assertReadable(text: Color, background: Color, what: String) {
        val a = text.compositeOver(background).luminance()
        val b = background.luminance()
        val contrast = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        assertTrue("$what: $contrast", contrast >= 4.5f)
    }
}
