package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.preferences.MinimalColors
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.ListPreference
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

internal class MinimalAppearanceVM : ViewModel(), KoinComponent {
    private val uiSettings: UiSettings by inject()

    val look = combine(uiSettings.homeScreenMinimalBackground, uiSettings.homeScreenMinimalColors, ::MinimalLook)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val weather = uiSettings.homeScreenMinimalWeather
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)

    fun setWeather(weather: Boolean) = uiSettings.setHomeScreenMinimalWeather(weather)

    fun setBackground(background: MinimalBackground) = uiSettings.setHomeScreenMinimalBackground(background)

    fun setColors(colors: MinimalColors) = uiSettings.setHomeScreenMinimalColors(colors)
}

@Composable
internal fun MinimalAppearancePreferences() {
    val viewModel: MinimalAppearanceVM = viewModel()
    val current by viewModel.look.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val look = current ?: return
    SwitchPreference(
        title = stringResource(R.string.preference_minimal_weather),
        summary = stringResource(R.string.preference_minimal_weather_summary),
        value = weather,
        onValueChanged = { viewModel.setWeather(it) },
    )
    ListPreference(
        title = stringResource(R.string.preference_minimal_background),
        items = MinimalBackground.entries.map { stringResource(it.label) to it },
        value = look.background,
        onValueChanged = { viewModel.setBackground(it) },
        itemLabel = { (label, item) ->
            Text(label, Modifier.weight(1f))
            MinimalThemeSwatch(look.copy(background = item))
        },
    )
    ListPreference(
        title = stringResource(R.string.preference_minimal_colors),
        items = MinimalColors.entries.map { stringResource(it.label) to it },
        value = look.colors,
        onValueChanged = { viewModel.setColors(it) },
        itemLabel = { (label, item) ->
            Text(label, Modifier.weight(1f))
            MinimalThemeSwatch(look.copy(colors = item))
        },
    )
}
