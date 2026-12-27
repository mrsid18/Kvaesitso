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
import de.mm20.launcher2.ui.launcher.pages.search.SearchPage
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalTime

/**
 * Metro brings its own home. All apps, People, Plans and search are shared pages, one set
 * to keep working, in the colors of Metro's look. The sky follows the day.
 */
internal object MetroPages : LayoutPages, KoinComponent {
    private val uiSettings: UiSettings by inject()

    override val name = R.string.home_layout_metro

    override val home = MetroHomeComponent

    override fun search(openKeyboard: Boolean) = SearchPage(MetroThemes, openKeyboard)

    override val pages: Map<GestureAction, ScaffoldComponent> = mapOf(
        GestureAction.AllApps to AppsPage(MetroThemes),
        GestureAction.People to PeoplePage(MetroThemes),
        GestureAction.Plans to PlansPage(MetroThemes),
    )

    /** Once [MetroThemes] has the stored look, so the pages never start in another one */
    override val ready: Flow<Unit>
        get() = uiSettings.homeScreenMetroLook.map {
            MetroThemes.look = it
            MetroThemes.sky = metroSkyAt(LocalTime.now().hour) // home, which follows the day, isn't in the assistant
        }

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
