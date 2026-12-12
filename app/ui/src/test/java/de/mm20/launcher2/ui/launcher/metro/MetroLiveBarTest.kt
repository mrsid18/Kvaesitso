package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MetroLiveBarTest {
    @Test fun excludesForegroundNoiseSummariesPrivateMediaAndFinishedProgress() {
        val ongoing = MetroRunningNotification("running", 1_000L, ongoing = true)
        val percent = ongoing.copy(key = "download", progress = 25, progressMax = 100)
        val items = selectMetroRunningItems(listOf(
            ongoing,
            percent,
            percent.copy(key = "ordinary", ongoing = false),
            percent.copy(key = "summary", groupSummary = true),
            percent.copy(key = "media", media = true),
            percent.copy(key = "secret", redacted = true),
            percent.copy(key = "complete", progress = 100),
            percent.copy(key = "overcomplete", progress = 101),
            percent.copy(key = "negative", progress = -1),
            percent.copy(key = "unknown max", progressMax = 0),
            percent.copy(key = "missing value", progress = null),
            ongoing.copy(key = "missing timestamp", chronometerAt = 0, countsDown = true),
        ), playingMedia = false)

        assertEquals(listOf(MetroRunningItem.Notification("download", 1_000L, 0.25f, false, null)), items)
    }

    @Test fun countdownsTakePriorityThenMostRecentProgressThenMedia() {
        val first = MetroRunningNotification("soon", 1_000L, ongoing = true, chronometerAt = 5_000L, countsDown = true)
        val last = first.copy(key = "later", postedAt = 2_000L, chronometerAt = 6_000L)
        val stopwatch = first.copy(key = "up", postedAt = 4_000L, countsDown = false)
        val download = MetroRunningNotification("download", 3_000L, ongoing = true, progress = 0, progressMax = 10)
        val items = selectMetroRunningItems(listOf(download, last, stopwatch, first), playingMedia = true)

        assertEquals(listOf("soon", "later", "up", "download"), items.filterIsInstance<MetroRunningItem.Notification>().map { it.key })
        assertEquals(MetroRunningItem.Media, items.last())
        assertEquals(items.drop(1), visibleMetroRunningItems(items, wallMillis = 5_000L))
        assertEquals(items.drop(2), visibleMetroRunningItems(items, wallMillis = 6_000L))
        assertTrue(visibleMetroRunningItems(listOf(items.first()), wallMillis = 5_000L).isEmpty())
        assertEquals(items.drop(2).dropLast(1), visibleMetroRunningItems(items, wallMillis = 6_000L, mediaFinished = true))
    }

    @Test fun indeterminateProgressKeepsTheItemWithoutAPercentage() {
        val download = MetroRunningNotification("download", 1_000L, ongoing = true, progress = 100, progressMax = 100, indeterminate = true)
        val item = selectMetroRunningItems(listOf(download), playingMedia = false).single() as MetroRunningItem.Notification

        assertTrue(item.indeterminate)
        assertNull(item.fraction)
    }

    @Test fun formatsChronometersWithoutShowingZeroBeforeCountdownEnds() {
        val timer = MetroChronometer(72_000L, countsDown = true)
        val stopwatch = MetroChronometer(10_000L, countsDown = false)

        assertEquals("1:12", formatMetroRunningTime(timer.millisAt(1L), Locale.US, roundUp = true))
        assertEquals("0:01", formatMetroRunningTime(timer.millisAt(71_999L), Locale.US, roundUp = true))
        assertEquals("0:00", formatMetroRunningTime(timer.millisAt(73_000L), Locale.US, roundUp = true))
        assertEquals("0:00", formatMetroRunningTime(stopwatch.millisAt(9_000L), Locale.US))
        assertEquals("1:01", formatMetroRunningTime(stopwatch.millisAt(71_999L), Locale.US))
        assertEquals("1:02:03", formatMetroRunningTime(3_723_450L, Locale.US))
    }
}
