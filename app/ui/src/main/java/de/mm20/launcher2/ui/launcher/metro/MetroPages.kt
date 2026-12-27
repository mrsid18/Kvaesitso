package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.LayoutPages
import de.mm20.launcher2.ui.launcher.minimal.MinimalAppsComponent
import de.mm20.launcher2.ui.launcher.minimal.MinimalPaint
import de.mm20.launcher2.ui.launcher.minimal.MinimalPeopleComponent
import de.mm20.launcher2.ui.launcher.minimal.MinimalPlansComponent
import de.mm20.launcher2.ui.launcher.minimal.MinimalTone
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent

/**
 * Metro brings its own home and finder. All apps, People, Plans and search are Minimal's pages, one set
 * to keep working, in the colors of Metro's sky. Metro has no appearance settings: the sky follows the day.
 */
internal object MetroPages : LayoutPages {
    override val name = R.string.home_layout_metro

    override val home = MetroHomeComponent

    override fun search(openKeyboard: Boolean) = MetroSearchComponent(openKeyboard)

    override val pages: Map<GestureAction, ScaffoldComponent> = mapOf(
        GestureAction.AllApps to MetroAppsPage,
        GestureAction.People to MetroPeoplePage,
        GestureAction.Plans to MetroPlansPage,
    )

    @Composable
    override fun Preview(modifier: Modifier) = MetroPreview(modifier)
}

/** Minimal's pages in Metro's colors: white on the ground of the sky. */
internal val MetroSky.tone: MinimalTone
    get() = MinimalTone(
        paint = MinimalPaint(MinimalPaint.Kind.Flat, listOf(ground)),
        ink = Color.White,
        muted = MetroMuted,
        soft = Color.White.copy(alpha = 0.1f),
    )

private object MetroAppsPage : MinimalAppsComponent() {
    override val pageTone get() = MetroThemes.sky.tone
    override val backdrop: Modifier get() = MetroThemes.backdrop
}

private object MetroPeoplePage : MinimalPeopleComponent() {
    override val pageTone get() = MetroThemes.sky.tone
    override val backdrop: Modifier get() = MetroThemes.backdrop
}

private object MetroPlansPage : MinimalPlansComponent() {
    override val pageTone get() = MetroThemes.sky.tone
    override val backdrop: Modifier get() = MetroThemes.backdrop
}
