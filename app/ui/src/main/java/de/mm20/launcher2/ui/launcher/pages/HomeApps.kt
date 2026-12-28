package de.mm20.launcher2.ui.launcher.pages

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import androidx.core.content.edit
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import kotlinx.coroutines.CoroutineScope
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

/** The key of the app of package [pkg], if it is among these apps. */
internal fun Map<String, Application>.keyOfPackage(pkg: String): String? =
    values.firstOrNull { it.componentName.packageName == pkg }?.key

/**
 * Which apps are on a home screen: pinned apps, then suggestions from usage and the phone app, then
 * [defaults]. Suggestions only change three times a day, so that apps don't move around under the
 * user's thumb.
 *
 * @param slotsName the preferences that remember which app is where
 * @param size how many apps home shows
 * @param defaults what fills the slots left, best first. Gets the eligible apps by key and the key
 * of the phone app. Only called when there are suggestions to compute.
 * @param arrange reorders the apps at each refresh. Gets the arranged, pinned and suggested keys.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeApps(
    scope: CoroutineScope,
    slotsName: String,
    size: Int,
    defaults: suspend (apps: Map<String, Application>, phone: String?) -> List<String>,
    arrange: ((arranged: List<String>, pinned: List<String>, suggested: List<String>) -> List<String>)? = null,
) : KoinComponent {
    private val context: Context by inject()
    private val appRepository: AppRepository by inject()
    private val favoritesService: FavoritesService by inject()
    private val badgeService: BadgeService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()

    private val slots by lazy { context.getSharedPreferences(slotsName, Context.MODE_PRIVATE) }

    val phonePackage: String? by lazy {
        context.packageManager.resolveActivity(Intent(Intent.ACTION_DIAL), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    fun label(app: Application) = app.labelOverride ?: app.label

    private fun favorites(level: PinnedLevel, limit: Int) = favoritesService.getFavorites(
        includeTypes = listOf(APP_DOMAIN),
        minPinnedLevel = level,
        maxPinnedLevel = level,
        limit = limit,
    ).map { it.filterIsInstance<Application>() }

    /** The apps on home, in order. */
    val ordered: Flow<List<Application>> = combine(
        favorites(PinnedLevel.ManuallySorted, size),
        favorites(PinnedLevel.AutomaticallySorted, size),
        favorites(PinnedLevel.FrequentlyUsed, size * 4),
        appRepository.findMany().filter { it.isNotEmpty() },
        searchableRepository.getKeys(
            includeTypes = listOf(APP_DOMAIN),
            maxVisibility = VisibilityLevel.Hidden,
        ).map { it.toSet() }.distinctUntilChanged(),
    ) { manual, automatic, frequent, installed, hidden ->
        val user = Process.myUserHandle()
        val apps = installed.filter { it.user == user && !it.isPrivate && it.key !in hidden }.associateBy { it.key }
        val period = refreshPeriod(LocalDateTime.now())
        val refresh = slots.getString("period", null) != period
        val previous = slots.getString("keys", null)?.takeIf { it.isNotEmpty() }?.split('\n').orEmpty()
        // Sorted by label, because Kvaesitso's own order changes with usage
        val pinned = (manual + automatic.sortedBy { label(it).lowercase() }).map { it.key }
        val skip = canSkipSuggestions(previous, pinned, apps.keys, size, refresh)
        val phone = if (skip) null else phonePackage?.let(apps::keyOfPackage)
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
            defaults = if (skip) emptyList() else defaults(apps, phone),
            eligible = apps.keys,
            size = size,
            refresh = refresh,
        )
        val keys = if (refresh && arrange != null) arrange(arranged, pinned, suggested) else arranged
        // Let the first suggestions after a restore appear without waiting for a refresh.
        val savePeriod = refresh && suggested.any { it != phone }
        if (keys != previous || savePeriod) slots.edit {
            if (keys != previous) putString("keys", keys.joinToString("\n"))
            if (savePeriod) putString("period", period)
        }
        keys.mapNotNull { apps[it] }
    }.flowOn(Dispatchers.Default).distinctUntilChanged().shareHomeOrdering(scope)

    /** Notification badges by app key, following Kvaesitso's badge setting. */
    val badges: StateFlow<Map<String, Int>> = ordered.flatMapLatest { list ->
        if (list.isEmpty()) flowOf(emptyMap())
        else combine(list.map { app -> badgeService.getBadge(app).map { app.key to it?.number } }) { all ->
            buildMap { for ((key, number) in all) if (number != null) put(key, number) }
        }
    }.catch { emit(emptyMap()) }.onStart { emit(emptyMap()) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    companion object {
        /** LauncherApp.Domain, which is internal to :data:applications. */
        const val APP_DOMAIN = "app"
    }
}
