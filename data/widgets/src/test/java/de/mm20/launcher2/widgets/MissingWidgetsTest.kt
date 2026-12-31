package de.mm20.launcher2.widgets

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class MissingWidgetsTest {
    private val calendar = CalendarWidget(UUID.randomUUID())
    private val dailyNote = NotesWidget(UUID.randomUUID(), NotesWidgetConfig(dailyNote = true))
    private val people = PeopleWidget(UUID.randomUUID())
    private val wanted = listOf(calendar, dailyNote, people)

    @Test
    fun `all are missing on an empty page`() {
        assertEquals(wanted, missingWidgets(wanted, emptyList()))
    }

    @Test
    fun `those that exist are skipped`() {
        val existing = listOf(
            CalendarWidget(UUID.randomUUID(), CalendarWidgetConfig(allDayEvents = false)),
            NotesWidget(UUID.randomUUID(), NotesWidgetConfig(storedText = "a", dailyNote = true)),
        )
        assertEquals(listOf(people), missingWidgets(wanted, existing))
    }

    @Test
    fun `a plain note is not the daily note`() {
        val existing = listOf(NotesWidget(UUID.randomUUID()), PeopleWidget(UUID.randomUUID()))
        assertEquals(listOf(calendar, dailyNote), missingWidgets(wanted, existing))
    }
}
