package de.mm20.launcher2.ui.launcher.minimal

import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.ui.launcher.LayoutPages
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent

internal object MinimalPages : LayoutPages {
    override val home = MinimalHomeComponent

    override fun search(openKeyboard: Boolean) = MinimalSearchComponent(openKeyboard)

    override val pages: Map<GestureAction, ScaffoldComponent> = mapOf(
        GestureAction.AllApps to MinimalAppsComponent,
        GestureAction.People to MinimalPeopleComponent,
        GestureAction.Plans to MinimalPlansComponent,
    )
}
