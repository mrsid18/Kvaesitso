package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Test

class MinimalSlotsTest {
    private val defaults = listOf("phone", "sms", "maps", "cal")
    private val all = (defaults + listOf("a", "b", "c", "d")).toSet()

    private fun arrange(
        previous: List<String> = emptyList(),
        pinned: List<String> = emptyList(),
        suggested: List<String> = emptyList(),
        installed: Set<String> = all,
        refresh: Boolean = true,
    ) = arrangeSlots(previous, pinned, suggested, defaults, installed, 4, refresh)

    @Test
    fun firstStartUsesDefaults() = assertEquals(defaults, arrange())

    @Test
    fun pinnedComeFirstInOrder() =
        assertEquals(listOf("b", "a", "phone", "sms"), arrange(pinned = listOf("b", "a")))

    @Test
    fun appsThatStayKeepTheirSlot() = assertEquals(
        listOf("phone", "sms", "a", "b"),
        arrange(previous = defaults, suggested = listOf("a", "sms", "b", "phone")),
    )

    @Test
    fun nothingMovesWithoutRefresh() =
        assertEquals(defaults, arrange(previous = defaults, suggested = listOf("a", "b"), refresh = false))

    @Test
    fun uninstalledAppIsReplaced() = assertEquals(
        setOf("phone", "maps", "cal", "a"),
        arrange(previous = defaults, suggested = listOf("a"), installed = all - "sms", refresh = false).toSet(),
    )

    @Test
    fun moreThanFitIsCut() =
        assertEquals(listOf("a", "b", "c", "d"), arrange(pinned = listOf("a", "b", "c", "d", "phone")))

    @Test
    fun timeOfDayBreaksTies() {
        val (a, b) = likelihood(listOf(0.3, 0.3), listOf(1, 8))
        assert(b > a)
    }
}
