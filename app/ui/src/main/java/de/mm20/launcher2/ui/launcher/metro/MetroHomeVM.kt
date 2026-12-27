package de.mm20.launcher2.ui.launcher.metro

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.launcher.minimal.arrangeSlots
import de.mm20.launcher2.ui.launcher.minimal.canSkipSuggestions
import de.mm20.launcher2.ui.launcher.minimal.refreshPeriod
import de.mm20.launcher2.ui.launcher.minimal.shareHomeOrdering
import de.mm20.launcher2.ui.launcher.minimal.suggestApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDateTime

/** An app on a tile. */
@Immutable
data class MetroApp(val app: Application, val label: String)

@OptIn(ExperimentalCoroutinesApi::class)
class MetroHomeVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val appRepository: AppRepository by inject()
    private val favoritesService: FavoritesService by inject()
    private val badgeService: BadgeService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()

    private fun favorites(level: PinnedLevel, limit: Int) = favoritesService.getFavorites(
        includeTypes = listOf(APP_DOMAIN),
        minPinnedLevel = level,
        maxPinnedLevel = level,
        limit = limit,
    ).map { it.filterIsInstance<Application>() }

    /**
     * Pinned apps, then suggestions from usage, then every other app by name, so that the tiles are
     * always filled. Suggestions only change three times a day, so that tiles don't move under the
     * user's thumb. This is Minimal's ordering, with slots of its own.
     */
    private val orderedApps: Flow<List<Application>> = combine(
        favorites(PinnedLevel.ManuallySorted, TILES),
        favorites(PinnedLevel.AutomaticallySorted, TILES),
        favorites(PinnedLevel.FrequentlyUsed, TILES * 4),
        appRepository.findMany().filter { it.isNotEmpty() },
        combine(
            searchableRepository.getKeys(includeTypes = listOf(APP_DOMAIN), maxVisibility = VisibilityLevel.Hidden),
            searchableRepository.getKeys(includeTypes = listOf(APP_DOMAIN), maxVisibility = VisibilityLevel.SearchOnly),
        ) { hidden, drawerExcluded -> hidden.toSet() to drawerExcluded.toSet() }.distinctUntilChanged(),
    ) { manual, automatic, frequent, installed, (hidden, drawerExcluded) ->
        val user = Process.myUserHandle()
        val apps = installed.filter { it.user == user && !it.isPrivate && it.key !in hidden }.associateBy { it.key }
        val period = refreshPeriod(LocalDateTime.now())
        val refresh = slots.getString("period", null) != period
        val previous = slots.getString("keys", null)?.takeIf { it.isNotEmpty() }?.split('\n').orEmpty()
        // Sorted by label, because Kvaesitso's own order changes with usage
        val pinned = (manual + automatic.sortedBy { label(it).lowercase() }).map { it.key }
        val skip = canSkipSuggestions(previous, pinned, apps.keys, TILES, refresh)
        val phone = if (skip) null else phonePackage?.let { pkg ->
            apps.values.firstOrNull { it.componentName.packageName == pkg }?.key
        }
        val suggested = if (skip) emptyList() else {
            val ranked = frequent.map { it.key }.filter { it in apps }
            suggestApps(
                ranked = ranked,
                weights = searchableRepository.getWeights(ranked).first(),
                launches = searchableRepository.getLaunchCounts(ranked).first(),
                phone = phone,
            )
        }
        val arranged = arrangeSlots(
            previous = previous,
            pinned = pinned,
            suggested = suggested,
            defaults = if (skip) emptyList() else listOfNotNull(phone) + apps.values
                .filter { it.key !in drawerExcluded }
                .sortedBy { label(it).lowercase() }
                .map { it.key },
            eligible = apps.keys,
            size = TILES,
            refresh = refresh,
        )
        // Tiles differ in size, so at each refresh the best ranked apps move to the big ones.
        // In between, nothing moves. Pinned apps stay where the user put them.
        val keys = if (!refresh) arranged else {
            val rank = suggested.withIndex().associate { it.value to it.index }
            val pinnedSet = pinned.toSet()
            metroRankTiles(arranged, arranged.takeWhile { it in pinnedSet }.size, { rank[it] ?: Int.MAX_VALUE })
        }
        // Let the first suggestions after a restore appear without waiting for a refresh.
        val savePeriod = refresh && suggested.any { it != phone }
        if (keys != previous || savePeriod) slots.edit {
            if (keys != previous) putString("keys", keys.joinToString("\n"))
            if (savePeriod) putString("period", period)
        }
        keys.mapNotNull { apps[it] }
    }.flowOn(Dispatchers.Default).distinctUntilChanged().shareHomeOrdering(viewModelScope)

    private val slots by lazy { context.getSharedPreferences("metro_slots", Context.MODE_PRIVATE) }

    private val phonePackage: String? by lazy {
        context.packageManager.resolveActivity(Intent(Intent.ACTION_DIAL), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    private fun label(app: Application) = app.labelOverride ?: app.label

    /** The apps on the tiles, in order. Null until loaded. */
    val apps: StateFlow<List<MetroApp>?> = orderedApps
        .map { list -> list.map { MetroApp(it, label(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Notification badges by app key, following Kvaesitso's badge setting. */
    val badges: StateFlow<Map<String, Int>> = orderedApps.flatMapLatest { list ->
        if (list.isEmpty()) flowOf(emptyMap())
        else combine(list.map { app -> badgeService.getBadge(app).map { app.key to it?.number } }) { all ->
            buildMap { for ((key, number) in all) if (number != null) put(key, number) }
        }
    }.catch { emit(emptyMap()) }.onStart { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private companion object {
        /** The apps of one sheet. See [MetroSheetSizes] for how they are laid out. */
        val TILES = MetroSheetApps

        /** LauncherApp.Domain, which is internal to :data:applications. */
        const val APP_DOMAIN = "app"
    }
}
