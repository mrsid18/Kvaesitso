package de.mm20.launcher2.ui.settings.homescreen

import de.mm20.launcher2.preferences.GestureAction.NoAction
import de.mm20.launcher2.preferences.GestureAction.Widgets
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.ui.GestureSettingsData
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPagesTest {
    private val none = GestureSettingsData(NoAction, NoAction, NoAction, NoAction, NoAction, NoAction, NoAction)

    @Test
    fun emptyFirstPageAndPopulatedPagesStayEditableWithoutGestures() {
        val visible = WidgetScreenTarget.entries.filter {
            widgetPageInUse(it, it == WidgetScreenTarget.Widgets3, none)
        }
        assertEquals(listOf(WidgetScreenTarget.Widgets1, WidgetScreenTarget.Widgets3), visible)
    }

    @Test
    fun emptyPagesOpenedBySwipeTapOrHomeAreEditable() {
        val gestures = none.copy(
            swipeRight = Widgets(WidgetScreenTarget.Widgets2),
            doubleTap = Widgets(WidgetScreenTarget.Widgets3),
            homeButton = Widgets(WidgetScreenTarget.Widgets4),
        )
        assertEquals(WidgetScreenTarget.entries, WidgetScreenTarget.entries.filter {
            widgetPageInUse(it, false, gestures)
        })
    }
}
