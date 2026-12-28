package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.ui.launcher.pages.HomeApps
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** An app on a tile. */
@Immutable
data class MetroApp(val app: Application, val label: String)

class MetroHomeVM : ViewModel(), KoinComponent {
    private val searchableRepository: SavableSearchableRepository by inject()

    /**
     * Pinned apps, then suggestions from usage, then every other app by name, so that the tiles are
     * always filled. There are as many as one sheet holds, see [MetroSheetSizes] for how they are
     * laid out.
     */
    private val homeApps: HomeApps = HomeApps(
        scope = viewModelScope,
        slotsName = "metro_slots",
        size = MetroSheetApps,
        defaults = { apps, phone ->
            val drawerExcluded = searchableRepository.getKeys(
                includeTypes = listOf(HomeApps.APP_DOMAIN),
                maxVisibility = VisibilityLevel.SearchOnly,
            ).first().toSet()
            listOfNotNull(phone) + apps.values
                .filter { it.key !in drawerExcluded }
                .sortedBy { homeApps.label(it).lowercase() }
                .map { it.key }
        },
        // Tiles differ in size, so at each refresh the best ranked apps move to the big ones.
        // In between, nothing moves. Pinned apps stay where the user put them.
        arrange = { arranged, pinned, suggested ->
            val rank = suggested.withIndex().associate { it.value to it.index }
            val pinnedSet = pinned.toSet()
            metroRankTiles(arranged, arranged.takeWhile { it in pinnedSet }.size, { rank[it] ?: Int.MAX_VALUE })
        },
    )

    /** The apps on the tiles, in order. Null until loaded. */
    val apps: StateFlow<List<MetroApp>?> = homeApps.ordered
        .map { list -> list.map { MetroApp(it, homeApps.label(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Notification badges by app key, following Kvaesitso's badge setting. */
    val badges: StateFlow<Map<String, Int>> = homeApps.badges
}
