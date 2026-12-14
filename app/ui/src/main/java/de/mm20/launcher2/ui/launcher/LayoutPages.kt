package de.mm20.launcher2.ui.launcher

import androidx.annotation.StringRes
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.HomeLayout
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.minimal.MinimalPages
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.scaffold.components.SearchComponent

/** What a [HomeLayout] puts on the screen. Shared code asks this instead of checking which layout is in use. */
internal interface LayoutPages {
    val home: ScaffoldComponent

    fun search(openKeyboard: Boolean): SearchComponent

    /** The pages that only exist in this layout, by the gesture action that opens them. */
    val pages: Map<GestureAction, ScaffoldComponent>
}

// Metro joins once its screens are here. Until then it can't be picked.
private val layouts: Map<HomeLayout, LayoutPages> = mapOf(
    HomeLayout.Minimal to MinimalPages,
)

internal val availableLayouts: Set<HomeLayout> get() = layouts.keys

internal val HomeLayout.pages: LayoutPages get() = layouts[this] ?: MinimalPages

@get:StringRes
internal val HomeLayout.label: Int
    get() = when (this) {
        HomeLayout.Minimal -> R.string.home_layout_minimal
        HomeLayout.Metro -> R.string.home_layout_metro
    }
