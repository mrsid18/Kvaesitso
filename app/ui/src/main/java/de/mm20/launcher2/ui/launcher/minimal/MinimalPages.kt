package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.LayoutPages
import de.mm20.launcher2.ui.launcher.pages.apps.AppsPage
import de.mm20.launcher2.ui.launcher.pages.people.PeoplePage
import de.mm20.launcher2.ui.launcher.pages.plans.PlansPage
import de.mm20.launcher2.ui.launcher.pages.search.SearchPage
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.today.DayPart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalTime

internal object MinimalPages : LayoutPages, KoinComponent {
    private val uiSettings: UiSettings by inject()

    override val name = R.string.home_layout_minimal

    override val home = MinimalHomeComponent

    override fun search(openKeyboard: Boolean): ScaffoldComponent = SearchPage(MinimalThemes, openKeyboard)

    override val pages: Map<GestureAction, ScaffoldComponent> = mapOf(
        GestureAction.AllApps to AppsPage(MinimalThemes),
        GestureAction.People to PeoplePage(MinimalThemes),
        GestureAction.Plans to PlansPage(MinimalThemes),
    )

    override val widgetsLook = MinimalThemes

    /** Once [MinimalThemes] has the stored look, so the pages never start in another one */
    override val ready: Flow<Unit>
        get() = combine(
            uiSettings.homeScreenMinimalBackground,
            uiSettings.homeScreenMinimalColors,
            ::MinimalLook,
        ).map {
            MinimalThemes.current = it
            MinimalThemes.part = DayPart.at(LocalTime.now()) // home, which follows the day, isn't in the assistant
        }

    @Composable
    override fun AppearancePreferences() = MinimalAppearancePreferences()

    @Composable
    override fun Preview(modifier: Modifier) = MinimalPreview(modifier)
}
