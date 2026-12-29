package de.mm20.launcher2.ui.settings.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.preferences.AppListStyle
import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.preferences.ui.UiSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class AppSearchSettingsScreenVM: ViewModel(), KoinComponent {
    private val searchUiSettings: SearchUiSettings by inject()
    private val uiSettings: UiSettings by inject()

    val showAppDetails = searchUiSettings.showAppDetails
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setHideAppDetails(hideAppDetails: Boolean) {
        searchUiSettings.setShowAppDetails(hideAppDetails)
    }

    val appListStyle = uiSettings.gridSettings.map { it.appListStyle }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setAppListStyle(style: AppListStyle) {
        uiSettings.setAppListStyle(style)
    }

    val showListIcons = uiSettings.gridSettings.map { it.showListIcons }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setShowListIcons(showIcons: Boolean) {
        uiSettings.setGridShowListIcons(showIcons)
    }
}