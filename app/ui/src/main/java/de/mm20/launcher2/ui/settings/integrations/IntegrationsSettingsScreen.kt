package de.mm20.launcher2.ui.settings.integrations

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.FeatureFlags
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.locals.LocalBackStack
import de.mm20.launcher2.ui.settings.feed.FeedIntegrationSettingsRoute
import de.mm20.launcher2.ui.settings.media.MediaIntegrationSettingsRoute
import de.mm20.launcher2.ui.settings.notes.NotesSettingsRoute
import de.mm20.launcher2.ui.settings.notes.NotesSettingsVM
import de.mm20.launcher2.ui.settings.notes.rememberVaultName
import de.mm20.launcher2.ui.settings.tasks.TasksIntegrationSettingsRoute
import de.mm20.launcher2.ui.settings.weather.WeatherIntegrationSettingsRoute
import kotlinx.serialization.Serializable

@Serializable
data object IntegrationsSettingsRoute : NavKey

@Composable
fun IntegrationsSettingsScreen() {
    val vaultName = rememberVaultName(viewModel<NotesSettingsVM>())
    val backStack = LocalBackStack.current

    PreferenceScreen(title = stringResource(R.string.preference_screen_integrations)) {
        item {
            PreferenceCategory {
                Preference(
                    title = stringResource(R.string.preference_weather_integration),
                    summary = stringResource(R.string.preference_weather_integration_summary),
                    icon = R.drawable.light_mode_24px,
                    onClick = {
                        backStack.add(WeatherIntegrationSettingsRoute)
                    }
                )
                Preference(
                    title = stringResource(R.string.preference_media_integration),
                    summary = stringResource(R.string.preference_media_integration_summary),
                    icon = R.drawable.play_circle_24px,
                    onClick = {
                        backStack.add(MediaIntegrationSettingsRoute)
                    }
                )
                if (FeatureFlags.feed) {
                    Preference(
                        title = stringResource(R.string.preference_feed_integration),
                        icon = R.drawable.news_24px,
                        onClick = {
                            backStack.add(FeedIntegrationSettingsRoute)
                        }
                    )
                }
            }
        }
        item {
            PreferenceCategory {
                Preference(
                    title = stringResource(R.string.preference_tasks_integration),
                    summary = stringResource(R.string.preference_tasks_integration_summary),
                    icon = R.drawable.check_24px_sharp,
                    onClick = {
                        backStack.add(TasksIntegrationSettingsRoute)
                    }
                )
                Preference(
                    title = stringResource(R.string.preference_notes_integration),
                    summary = vaultName?.let { stringResource(R.string.preference_vault_summary, it) }
                        ?: stringResource(R.string.minimal_plans_choose_vault),
                    icon = R.drawable.notes_24px,
                    onClick = { backStack.add(NotesSettingsRoute) },
                )
            }
        }
    }
}
