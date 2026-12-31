package de.mm20.launcher2.ui.launcher

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.HomeLayout
import de.mm20.launcher2.ui.launcher.metro.MetroPages
import de.mm20.launcher2.ui.launcher.minimal.MinimalPages
import de.mm20.launcher2.ui.launcher.pages.PageLook
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * What a [HomeLayout] puts on the screen. Shared code asks this instead of checking which layout is in use.
 *
 * To add a layout: add it to [HomeLayout] with its default gestures, implement this in a package of its own,
 * and list it in [layouts].
 */
internal interface LayoutPages {
    @get:StringRes
    val name: Int

    val home: ScaffoldComponent

    fun search(openKeyboard: Boolean): ScaffoldComponent

    /** The pages that only exist in this layout, by the gesture action that opens them. */
    val pages: Map<GestureAction, ScaffoldComponent>

    /** The look of the widget pages, null to leave them as cards in the colors of the app. */
    val widgetsLook: PageLook? get() = null

    /**
     * Collected while the launcher is open. Nothing is shown before the first value, so a layout can load
     * what it would otherwise start without, like its colors.
     */
    val ready: Flow<Unit> get() = flowOf(Unit)

    /** Appearance controls shown below the home layout picker. */
    @Composable
    fun AppearancePreferences() {
    }

    /** A small drawing of home in its current look, for the home layout picker. */
    @Composable
    fun Preview(modifier: Modifier) {
    }
}

private val layouts: Map<HomeLayout, LayoutPages> = mapOf(
    HomeLayout.Minimal to MinimalPages,
    HomeLayout.Metro to MetroPages,
)

internal val availableLayouts: Set<HomeLayout> get() = layouts.keys

internal val HomeLayout.pages: LayoutPages get() = layouts[this] ?: MinimalPages
