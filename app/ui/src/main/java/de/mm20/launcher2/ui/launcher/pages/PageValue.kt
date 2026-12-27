package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow

/** The scaffold keeps hidden pages composed. Leave their last snapshot in place without subscribing. */
@Composable
internal fun <T> StateFlow<T>.pageValue(shown: Boolean): T =
    if (shown) collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED).value else value
