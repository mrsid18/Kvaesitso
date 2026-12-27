package de.mm20.launcher2.widgets

import de.mm20.launcher2.database.entities.WidgetEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class NotesWidgetTest {
    private val id = UUID.randomUUID()

    @Test
    fun `reads a config stored before the daily note`() {
        val config = """{"storedText":"Milk","linkedFile":"content://notes/a.md","lastSyncSuccessful":true}"""

        val widget = Widget.fromDatabaseEntity(WidgetEntity(type = "notes", config = config, position = 0, id = id))

        assertEquals(NotesWidget(id, NotesWidgetConfig("Milk", "content://notes/a.md", true, dailyNote = false)), widget)
    }

    @Test
    fun `is the same after being stored`() {
        val widget = NotesWidget(id, NotesWidgetConfig("Milk", "content://notes/a.md", true, dailyNote = true))

        val entity = widget.toDatabaseEntity(position = 2)

        assertEquals(widget, Widget.fromDatabaseEntity(entity))
    }
}
