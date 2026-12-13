package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.profiles.ProfileManager
import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.StringNormalizer
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

class MinimalAppsVM : ViewModel(), KoinComponent {
    private val appRepository: AppRepository by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val profileManager: ProfileManager by inject()
    private val badgeService: BadgeService by inject()
    private val stringNormalizer: StringNormalizer by inject()
    private val searchUiSettings: SearchUiSettings by inject()

    /** Kvaesitso's setting for whether Enter opens the best match. */
    val launchOnEnter: StateFlow<Boolean> = searchUiSettings.launchOnEnter
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** Null until the first load. Hidden apps and locked private space apps are left out. */
    val groups: StateFlow<AppGroups?> = combine(
        appRepository.findMany(),
        searchableRepository.getKeys(
            includeTypes = listOf("app"),
            maxVisibility = VisibilityLevel.SearchOnly,
        ),
        profileManager.profiles,
    ) { apps, hiddenKeys, profiles ->
        withContext(Dispatchers.Default) {
            val hidden = hiddenKeys.toHashSet()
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

/** Where the menu of a held app goes: [tops] are the items, [shortcuts] of them being shortcuts, App info last. */
internal class HoldLayout(val nameTop: Float, val tops: List<Float>, val shortcuts: Int, val below: Boolean)

/**
 * The held app's name stays on its row (shifted only to be fully inside the area), the items go on
 * rows below it, or above it where there is no room below. As many shortcuts as fit are kept, and
 * App info always.
 */
internal fun holdLayout(rowTop: Float, areaHeight: Float, rowHeight: Float, shortcuts: Int): HoldLayout {
    val last = (areaHeight - rowHeight).coerceAtLeast(0f)
    val name = rowTop.coerceIn(0f, last)
    if (rowHeight <= 0f) return HoldLayout(name, listOf(name), 0, true)
    val below = floor((areaHeight - name - rowHeight) / rowHeight + 0.01f).toInt().coerceAtLeast(0)
    val above = floor(name / rowHeight + 0.01f).toInt().coerceAtLeast(0)
    val needed = shortcuts + 1
    val down = below >= needed || (above < needed && below >= above)
    val n = needed.coerceAtMost((if (down) below else above).coerceAtLeast(1))
    val tops = List(n) { k -> (if (down) name + rowHeight * (k + 1) else name - rowHeight * (k + 1)).coerceIn(0f, last) }
    return HoldLayout(name, tops, n - 1, down)
}
