package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroMotionTest {
    @Test
    fun unfoldFacesFadeWithoutOverlapping() {
        assertEquals(.5f, metroClosedAlpha(1f / 6f), .001f)
        assertEquals(.5f, metroOpenAlpha(.75f), .001f)
        for (step in 0..100) {
            val p = step / 100f
            assertEquals(0f, metroClosedAlpha(p) * metroOpenAlpha(p), 0f)
        }
        assertEquals(1f, metroClosedAlpha(-.1f), 0f)
        assertEquals(1f, metroOpenAlpha(1.1f), 0f)
    }

    @Test
    fun touchTiltIsCenteredSymmetricAndClampedOutsideTheTile() {
        assertEquals(0f, metroTilt(120f, 240f), 0f)
        assertEquals(-metroTilt(24f, 96f), metroTilt(72f, 96f), 0f)
        assertTrue(metroTilt(60f, 96f) in 0f..metroTilt(90f, 96f))
        assertEquals(metroTilt(96f, 96f), metroTilt(200f, 96f), 0f)
        assertEquals(0f, metroTilt(Float.NaN, 96f), 0f)
        assertEquals(0f, metroTilt(20f, 0f), 0f)
    }

    @Test
    fun staggerCompressesLongBatchesWithoutDelayingSingleTiles() {
        assertEquals(0, metroStaggerDelay(0, 1, 30, 200, 100))
        assertEquals(listOf(0, 30, 60), (0..2).map { metroStaggerDelay(it, 3, 30, 200, 100) })
        val batch = (0..200).map { metroStaggerDelay(it, 201, 30, 200, 100) }
        assertTrue(batch.zipWithNext().all { (previous, next) -> next - previous in 0..30 })
        assertTrue(batch.last() > batch[batch.size / 2])
        assertTrue(batch.last() + 100 <= 200)
        val rows = (0..7).map { metroStaggerDelay(it, 8, 24, 192, 100) }
        assertTrue(rows.zipWithNext().all { (previous, next) -> previous < next })
        assertTrue(rows.last() + 100 < 200)
    }

    @Test
    fun onlyPositiveFiniteSystemScalesRunMotion() {
        assertFalse(metroMotionEnabled(0f))
        assertFalse(metroMotionEnabled(Float.NaN))
        assertFalse(metroMotionEnabled(-1f))
        assertTrue(metroMotionEnabled(.5f))
        assertTrue(metroMotionEnabled(2f))
    }

    @Test
    fun closeDuringOpenKeepsAFaceToFoldAndReopeningSurvivesCleanup() {
        val opening = MetroReveal<String>().retarget("tile")
        val folding = opening.retarget(null)
        assertNull(folding.target)
        assertEquals("tile", folding.drawn)
        assertNull(folding.settle().drawn)
        val reopened = folding.retarget("tile")
        assertEquals("tile", reopened.settle().drawn)
        assertEquals("other", folding.retarget("other").drawn)
    }

    @Test
    fun unfoldReversalCarriesPositionAndVelocityThenCompletes() {
        val spec = MetroMotion.unfoldTimeline
        val interruptedAt = 100_000_000L
        val position = spec.getValueFromNanos(interruptedAt, 0f, 1f, 0f)
        val velocity = spec.getVelocityFromNanos(interruptedAt, 0f, 1f, 0f)
        assertEquals(position, spec.getValueFromNanos(0L, position, 0f, velocity), .00001f)
        assertEquals(velocity, spec.getVelocityFromNanos(100_000L, position, 0f, velocity), .05f)
        val midFold = spec.getValueFromNanos(interruptedAt, position, 0f, velocity)
        val foldVelocity = spec.getVelocityFromNanos(interruptedAt, position, 0f, velocity)
        assertTrue(midFold < position && foldVelocity < 0f)
        assertEquals(foldVelocity, spec.getVelocityFromNanos(100_000L, midFold, 1f, foldVelocity), .05f)
        val duration = spec.getDurationNanos(midFold, 1f, foldVelocity)
        assertEquals(1f, spec.getValueFromNanos(duration, midFold, 1f, foldVelocity), .00001f)
    }
}
