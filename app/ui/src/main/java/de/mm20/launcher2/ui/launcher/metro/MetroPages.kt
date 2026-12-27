package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.LayoutPages
import de.mm20.launcher2.ui.launcher.pages.PagePaint
import de.mm20.launcher2.ui.launcher.pages.PageTone
import de.mm20.launcher2.ui.launcher.pages.apps.AppsPage
import de.mm20.launcher2.ui.launcher.pages.people.PeoplePage
import de.mm20.launcher2.ui.launcher.pages.plans.PlansPage
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Metro brings its own home and finder. All apps, People, Plans and search are shared pages, one set
 * to keep working, in the colors of Metro's look. The sky follows the day.
 */
internal object MetroPages : LayoutPages, KoinComponent {
    private val uiSettings: UiSettings by inject()

    override val name = R.string.home_layout_metro

    override val home = MetroHomeComponent

    override fun search(openKeyboard: Boolean) = MetroSearchComponent(openKeyboard)

    override val pages: Map<GestureAction, ScaffoldComponent> = mapOf(
        GestureAction.AllApps to MetroAppsPage,
        GestureAction.People to MetroPeoplePage,
        GestureAction.Plans to MetroPlansPage,
    )

    /** Once [MetroThemes] has the stored look, so the pages never start in another one */
    override val ready: Flow<Unit>
        get() = uiSettings.homeScreenMetroLook.map { MetroThemes.look = it }

    @Composable
    override fun AppearancePreferences() = MetroAppearancePreferences()

    @Composable
    override fun Preview(modifier: Modifier) = MetroPreview(modifier)
}

/** Shared pages in Metro's colors: white on its ground. */
internal val MetroPalette.tone: PageTone
    get() = PageTone(
        paint = PagePaint(PagePaint.Kind.Flat, listOf(ground)),
        ink = Color.White,
        muted = muted,
        soft = Color.White.copy(alpha = 0.1f),
    )

private object MetroAppsPage : AppsPage() {
    override val pageTone get() = MetroThemes.palette.tone
    override val backdrop: Modifier get() = MetroThemes.backdrop
}

private object MetroPeoplePage : PeoplePage() {
    override val pageTone get() = MetroThemes.palette.tone
    override val backdrop: Modifier get() = MetroThemes.backdrop
}

private object MetroPlansPage : PlansPage() {
    override val pageTone get() = MetroThemes.palette.tone
    override val backdrop: Modifier get() = MetroThemes.backdrop
}
