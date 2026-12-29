package de.mm20.launcher2.ui.launcher.pages.apps

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.badges.Badge
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIcon
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.profiles.ProfileManager
import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.StringNormalizer
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.ui.launcher.pages.search.filterLabels
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.text.Collator
import java.text.Normalizer
import kotlin.math.floor

@Immutable
data class AppEntry(val app: Application, val label: String, val isWork: Boolean, val normalizedLabel: String)

/** All apps, grouped by initial letter. [letters] and [groups] have the same size and order. */
@Immutable
class AppGroups(
    val letters: ImmutableList<String>,
    val groups: ImmutableList<ImmutableList<AppEntry>>,
    val count: Int,
)

class AppsVM : ViewModel(), KoinComponent {
    private val appRepository: AppRepository by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val profileManager: ProfileManager by inject()
    private val badgeService: BadgeService by inject()
    private val stringNormalizer: StringNormalizer by inject()
    private val searchUiSettings: SearchUiSettings by inject()
    private val iconService: IconService by inject()

    /** Kvaesitso's setting for whether Enter opens the best match. */
    val launchOnEnter: StateFlow<Boolean> = searchUiSettings.launchOnEnter
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** Null until the first load. Hidden apps and locked private space apps are left out. */
    val groups: StateFlow<AppGroups?> = combine(
        appRepository.findMany(),
        searchableRepository.getKeys(
            includeTypes = listOf("app"),
            maxVisibility = VisibilityLevel.SearchOnly,
        ).map { it.toSet() }.distinctUntilChanged(),
        profileManager.profiles,
    ) { apps, hidden, profiles ->
        withContext(Dispatchers.Default) {
            val work = profiles.find { it.type == Profile.Type.Work }?.userHandle
            group(
                apps.filter { !it.isPrivate && it.key !in hidden }
                    .map {
                        val label = it.labelOverride ?: it.label
                        AppEntry(it, label, work != null && it.user == work, stringNormalizer.normalize(label))
                    }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Number of the notification badge of [app], null for none. Follows Kvaesitso's badge setting. */
    fun badge(app: Application): Flow<Int?> = badgeService.getBadge(app).map { it?.number }

    /** The whole badge, to draw on an icon */
    fun iconBadge(app: Application): Flow<Badge?> = badgeService.getBadge(app)

    private val icons = HashMap<Pair<String, Int>, StateFlow<LauncherIcon?>>()

    /** Kept, so a row that scrolls back in has its icon at once. */
    fun icon(app: Application, size: Int): StateFlow<LauncherIcon?> = icons.getOrPut(app.key to size) {
        iconService.getIcon(app, size)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    }

    /** The apps whose name matches [query], best first. */
    fun search(query: String): List<AppEntry> {
        val entries = groups.value?.groups?.flatten().orEmpty()
        return filterLabels(stringNormalizer.normalize(query.trim()), entries.map { it.normalizedLabel })
            .map { entries[it] }
    }

    private fun group(entries: List<AppEntry>): AppGroups {
        val collator = Collator.getInstance()
        val byLetter = sortedMapOf<String, MutableList<AppEntry>>(
            compareBy<String> { it == OTHER }.thenBy { it }
        )
        for (e in entries.sortedWith { a, b -> collator.compare(a.label, b.label) }) {
            byLetter.getOrPut(initialOf(e.label)) { mutableListOf() } += e
        }
        return AppGroups(
            letters = byLetter.keys.toList().toImmutableList(),
            groups = byLetter.values.map { it.toImmutableList() }.toImmutableList(),
            count = entries.size,
        )
    }

    internal companion object {
        const val OTHER = "#"

        /** A-Z for labels starting with a (possibly accented) latin letter, "#" for the rest. */
        fun initialOf(label: String): String {
            val first = Normalizer.normalize(label.trimStart(), Normalizer.Form.NFD)
                .firstOrNull()?.uppercaseChar()
            return if (first != null && first in 'A'..'Z') first.toString() else OTHER
        }
    }
}

internal class HoldLayout(val nameTop: Float, val tops: List<Float>, val shortcuts: Int, val below: Boolean)

/** Prefer below the name. Drop shortcuts before moving the name to make room for the actions. */
internal fun holdLayout(
    rowTop: Float, areaHeight: Float, rowHeight: Float, shortcuts: Int, actions: Int,
): HoldLayout {
    val last = (areaHeight - rowHeight).coerceAtLeast(0f)
    val row = rowTop.coerceIn(0f, last)
    if (rowHeight <= 0f) return HoldLayout(row, emptyList(), 0, true)
    val below = floor((last - row) / rowHeight).toInt()
    val above = floor(row / rowHeight).toInt()
    val down = below >= shortcuts + actions || below >= above
    val room = if (down) below else above
    val kept = shortcuts.coerceAtMost((room - actions).coerceAtLeast(0))
    val name = if (down) row.coerceAtMost(last - actions * rowHeight).coerceAtLeast(0f)
        else row.coerceAtLeast(actions * rowHeight).coerceAtMost(last)
    val step = if (down) rowHeight else -rowHeight
    return HoldLayout(name, List(kept + actions) { name + step * (it + 1) }, kept, down)
}
