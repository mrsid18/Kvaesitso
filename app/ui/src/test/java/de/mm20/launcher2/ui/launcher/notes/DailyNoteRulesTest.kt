package de.mm20.launcher2.ui.launcher.notes

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

class DailyNoteRulesTest {
    @Test
    fun jotsSurviveWritingAndReading() {
        val jot = Jot(LocalTime.of(9, 5), "Robin likes The Overstory")
        assertEquals("- 09:05 Robin likes The Overstory", jotLine(jot))
        assertEquals(listOf(jot), readJots("# Friday\n\nSome text\n- a list item\n${jotLine(jot)}\n- 27:10 no time\n- [ ] 9:00 task"))
    }

    @Test
    fun readsWindowsLineEnds() {
        assertEquals(listOf(Jot(LocalTime.of(9, 5), "A"), Jot(LocalTime.of(10, 0), "B")), readJots("- 9:05 A\r\n* 10:00 B\r\n"))
    }

    @Test
    fun noteNamesFollowMomentFormats() {
        val at = LocalDateTime.of(2026, 1, 2, 15, 4)
        fun format(f: String) = momentFormat(f, at, Locale.US)
        assertEquals("2026-01-02", format("YYYY-MM-DD"))
        assertEquals("2026/01-January/2026-01-02-Friday", format("YYYY/MM-MMMM/YYYY-MM-DD-dddd"))
        assertEquals("Daily 2nd Jan 26", format("[Daily] Do MMM YY"))
        assertEquals("2026-W01", format("GGGG-[W]WW"))
        assertEquals("3:04 pm", format("h:mm a"))
    }

    @Test
    fun templatesAreFilled() {
        val at = LocalDateTime.of(2026, 1, 2, 15, 4)
        assertEquals(
            "# 2026-01-02\nFriday 2026-01-02 15:04 {{other}} \$1",
            fillNoteTemplate("# {{title}}\n{{date:dddd}} {{date}} {{time}} {{other}} \$1", "2026-01-02", at, Locale.US),
        )
    }
}
