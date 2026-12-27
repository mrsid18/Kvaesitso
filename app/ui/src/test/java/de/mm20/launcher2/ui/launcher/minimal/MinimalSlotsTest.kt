package de.mm20.launcher2.ui.launcher.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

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
    fun hiddenAppIsReplacedInPlaceEvenIfStillPinnedOrSuggested() {
        val eligible = all - "sms"
        val pinned = listOf("phone", "sms")
        assertFalse(canSkipSuggestions(defaults, pinned, eligible, 4, false))
        assertEquals(
            listOf("phone", "a", "maps", "cal"),
            arrange(defaults, pinned, listOf("sms", "a"), eligible, refresh = false),
        )
    }

    @Test
    fun skippingSuggestionsPreservesTheFullArrangement() {
        fun check(pins: List<String>, installed: Set<String>) {
            assertTrue(canSkipSuggestions(defaults, pins, installed, 4, false))
            assertEquals(
                arrange(defaults, pins, listOf("b", "c"), installed, refresh = false),
                arrangeSlots(defaults, pins, emptyList(), emptyList(), installed, 4, false),
            )
        }
        check(emptyList(), all)
        check(listOf("maps"), all)
        check(listOf("a"), all - "sms")
    }

    @Test
    fun moreThanFitIsCut() =
        assertEquals(listOf("a", "b", "c", "d"), arrange(pinned = listOf("a", "b", "c", "d", "phone")))

    @Test
    fun phoneComesAfterMuchUsedApps() = assertEquals(
        listOf("a", "phone", "b"),
        suggestApps(
            ranked = listOf("a", "b", "c"),
            weights = mapOf("a" to 0.1, "b" to 0.09, "c" to 0.05),
            launches = mapOf("a" to 5, "b" to 3, "c" to 2),
            phone = "phone",
        ),
    )

    @Test
    fun muchUsedPhoneIsListedOnce() = assertEquals(
        listOf("phone", "a"),
        suggestApps(listOf("phone", "a"), mapOf("phone" to 0.3, "a" to 0.2), emptyMap(), "phone"),
    )

    @Test
    fun usedAppsComeBeforeOtherDefaults() = assertEquals(
        listOf("a", "phone", "b", "sms"),
        arrange(suggested = listOf("a", "phone", "b")),
    )

    @Test
    fun suggestionsChangeAtSixNoonAndSix() {
        fun at(day: Int, hour: Int, minute: Int = 0) = refreshPeriod(LocalDateTime.of(2026, 12, day, hour, minute))
        assertEquals(at(14, 6), at(14, 11, 59))
        assertEquals(at(14, 12), at(14, 17, 59))
        assertEquals(at(14, 18), at(15, 5, 59))
        assertEquals(4, setOf(at(14, 6), at(14, 12), at(14, 18), at(15, 6)).size)
    }

    @Test
    fun timeOfDayBreaksTies() {
        val (a, b) = likelihood(listOf(0.3, 0.3), listOf(1, 8))
        assert(b > a)
    }
}
