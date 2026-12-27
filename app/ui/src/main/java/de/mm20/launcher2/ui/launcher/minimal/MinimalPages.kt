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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

internal object MinimalPages : LayoutPages, KoinComponent {
    private val uiSettings: UiSettings by inject()

    override val name = R.string.home_layout_minimal

    override val home = MinimalHomeComponent

    override fun search(openKeyboard: Boolean): ScaffoldComponent = MinimalSearchPage(openKeyboard)

    override val pages: Map<GestureAction, ScaffoldComponent> = mapOf(
        GestureAction.AllApps to MinimalAppsPage,
        GestureAction.People to MinimalPeoplePage,
        GestureAction.Plans to MinimalPlansPage,
    )

    /** Once [MinimalThemes] has the stored look, so the pages never start in another one */
    override val ready: Flow<Unit>
        get() = combine(
            uiSettings.homeScreenMinimalBackground,
            uiSettings.homeScreenMinimalColors,
            ::MinimalLook,
        ).map { MinimalThemes.current = it }

    @Composable
    override fun AppearancePreferences() = MinimalAppearancePreferences()

    @Composable
    override fun Preview(modifier: Modifier) = MinimalPreview(modifier)
}

private object MinimalAppsPage : AppsPage() {
    override val pageTone get() = MinimalThemes.tone
    override val backdrop: Modifier get() = MinimalThemes.backdrop
}

private object MinimalPeoplePage : PeoplePage() {
    override val pageTone get() = MinimalThemes.tone
    override val backdrop: Modifier get() = MinimalThemes.backdrop
}

private object MinimalPlansPage : PlansPage() {
    override val pageTone get() = MinimalThemes.tone
    override val backdrop: Modifier get() = MinimalThemes.backdrop
}

private class MinimalSearchPage(openKeyboard: Boolean) : SearchPage(openKeyboard) {
    override val searchTone get() = MinimalThemes.tone
    override val backdrop: Modifier get() = MinimalThemes.backdrop
}
