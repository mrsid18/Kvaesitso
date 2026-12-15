package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.ui.Modifier
import de.mm20.launcher2.ui.launcher.minimal.MinimalSearchComponent
import de.mm20.launcher2.ui.launcher.minimal.MinimalTone

/**
 * Search of the Metro layout. The engine, the matching and the page are Minimal's, there is one
 * search to keep working; only the colors are Metro's: white on the ground of the sky.
 */
internal class MetroSearchComponent(openKeyboard: Boolean) : MinimalSearchComponent(openKeyboard) {
    override val searchTone: MinimalTone
        get() = MetroThemes.sky.tone

    override val backdrop: Modifier get() = MetroThemes.backdrop
}
