package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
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
}
