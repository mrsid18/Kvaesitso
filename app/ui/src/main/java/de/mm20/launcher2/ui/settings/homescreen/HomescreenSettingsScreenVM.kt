package de.mm20.launcher2.ui.settings.homescreen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.HomeLayout
import de.mm20.launcher2.preferences.ScreenOrientation
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.ui.GestureSettings
import de.mm20.launcher2.preferences.ui.GestureSettingsData
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

class HomescreenSettingsScreenVM(
    gestures: GestureSettings,
    widgets: WidgetRepository,
    private val uiSettings: UiSettings,
) : ViewModel() {

    val layout = uiSettings.homeScreenLayout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setLayout(layout: HomeLayout) {
        uiSettings.setHomeScreenLayout(layout)
    }

    val fixedRotation = uiSettings.orientation.map { it != ScreenOrientation.Auto }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setFixedRotation(fixedRotation: Boolean) {
        uiSettings.setOrientation(if (fixedRotation) ScreenOrientation.Portrait else ScreenOrientation.Auto)
    }

    val widgetPages = combine(
        gestures,
        combine(WidgetScreenTarget.entries.map { widgets.get(parent = it.id) }) { it },
    ) { actions, pages ->
        WidgetScreenTarget.entries.associateWith { pages[it.ordinal] }
            .filter { (target, items) -> widgetPageInUse(target, items.isNotEmpty(), actions) }
    }

    val widgetEditButton = uiSettings.widgetEditButton
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setWidgetEditButton(editButton: Boolean) {
        uiSettings.setWidgetEditButton(editButton)
    }

    companion object : KoinComponent {
        val Factory = viewModelFactory {
            initializer {
                HomescreenSettingsScreenVM(
                    gestures = get(),
                    widgets = get(),
                    uiSettings = get(),
                )
            }
        }
    }
}

internal fun widgetPageInUse(
    target: WidgetScreenTarget,
    hasWidgets: Boolean,
    gestures: GestureSettingsData,
): Boolean = target == WidgetScreenTarget.Default || hasWidgets || with(gestures) {
    GestureAction.Widgets(target) in listOf(
        swipeUp, swipeDown, swipeLeft, swipeRight, doubleTap, longPress, homeButton,
    )
}
