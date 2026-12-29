package de.mm20.launcher2.ui.settings.apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.preferences.AppListStyle
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.ListPreference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import kotlinx.serialization.Serializable

@Serializable
data object AppSearchSettingsRoute : NavKey

@Composable
fun AppSearchSettingsScreen() {

    val viewModel = viewModel<AppSearchSettingsScreenVM>()

    val showAppDetails by viewModel.showAppDetails.collectAsStateWithLifecycle()
    val appListStyle by viewModel.appListStyle.collectAsStateWithLifecycle()
    val showListIcons by viewModel.showListIcons.collectAsStateWithLifecycle()

    PreferenceScreen(
        title = stringResource(R.string.preference_search_apps)
    ) {
        item {
            PreferenceCategory {
                SwitchPreference(
                    title = stringResource(R.string.preference_search_apps_show_details),
                    summary = stringResource(R.string.preference_search_apps_show_details_summary),
                    value = showAppDetails == true,
                    onValueChanged = {
                        viewModel.setHideAppDetails(it)
                    }
                )
            }
        }
        item {
            PreferenceCategory {
                appListStyle?.let { style ->
                    AppListStylePreference(style) { viewModel.setAppListStyle(it) }
                }
                AnimatedVisibility(appListStyle == AppListStyle.List) {
                    SwitchPreference(
                        title = stringResource(R.string.preference_grid_list_icons),
                        summary = stringResource(R.string.preference_grid_list_icons_summary),
                        value = showListIcons == true,
                        onValueChanged = {
                            viewModel.setShowListIcons(it)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppListStylePreference(value: AppListStyle, onValueChanged: (AppListStyle) -> Unit) {
    ListPreference(
        title = stringResource(R.string.preference_app_list_style),
        items = AppListStyle.entries.map {
            stringResource(
                when (it) {
                    AppListStyle.Minimal -> R.string.home_layout_minimal
                    AppListStyle.List -> R.string.app_list_style_list
                    AppListStyle.Grid -> R.string.preference_category_grid
                }
            ) to it
        },
        value = value,
        onValueChanged = onValueChanged,
    )
}
