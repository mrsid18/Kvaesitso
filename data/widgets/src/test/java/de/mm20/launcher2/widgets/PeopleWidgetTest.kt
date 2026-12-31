package de.mm20.launcher2.widgets

import de.mm20.launcher2.database.entities.WidgetEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class PeopleWidgetTest {
    @Test
    fun `is the same after being stored`() {
        val id = UUID.randomUUID()
        val parent = UUID.randomUUID()

        val entity = PeopleWidget(id).toDatabaseEntity(position = 2, parentId = parent)

        assertEquals(WidgetEntity(type = "people", config = null, position = 2, id = id, parentId = parent), entity)
        assertEquals(PeopleWidget(id), Widget.fromDatabaseEntity(entity))
    }
}
