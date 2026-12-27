package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.Modifier
import de.mm20.launcher2.ui.launcher.pages.PageTone
import de.mm20.launcher2.ui.launcher.pages.search.SearchPage

/**
 * Search of the Metro layout. The engine, the matching and the page are shared, there is one
 * search to keep working; only the colors are Metro's: white on Metro's ground.
 */
internal class MetroSearchComponent(openKeyboard: Boolean) : SearchPage(openKeyboard) {
    override val searchTone: PageTone
        get() = MetroThemes.palette.tone

    override val backdrop: Modifier get() = MetroThemes.backdrop
}
