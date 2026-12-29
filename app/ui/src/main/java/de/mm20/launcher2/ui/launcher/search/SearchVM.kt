package de.mm20.launcher2.ui.launcher.search

import android.content.Context
import android.os.UserHandle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.search.CalendarSearchSettings
import de.mm20.launcher2.preferences.search.ContactSearchSettings
import de.mm20.launcher2.preferences.search.FileSearchSettings
import de.mm20.launcher2.preferences.search.SearchFilterSettings
import de.mm20.launcher2.preferences.search.ShortcutSearchSettings
import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.profiles.ProfileManager
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.SearchFilters
import de.mm20.launcher2.search.SearchResults
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.search.Searchable
import de.mm20.launcher2.search.StringNormalizer
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.search.data.Calculator
import de.mm20.launcher2.search.data.UnitConverter
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.searchactions.actions.SearchAction
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.launcher.pages.search.RankInput
import de.mm20.launcher2.ui.launcher.pages.search.Ranked
import de.mm20.launcher2.ui.launcher.pages.search.SearchChoices
import de.mm20.launcher2.ui.launcher.pages.search.bestOf
import de.mm20.launcher2.ui.launcher.pages.search.matchesPhoneNumber
import de.mm20.launcher2.ui.launcher.pages.search.rank
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap

/** A result and its place among all of them. */
internal class RankedResult(val item: SavableSearchable, val ranked: Ranked, val isWork: Boolean)

/** Everything found for [query], best first. */
internal class RankedResults(val query: String, val results: List<RankedResult>)

class SearchVM : ViewModel(), KoinComponent {

    private val context: Context by inject()
    private val favoritesService: FavoritesService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val profileManager: ProfileManager by inject()
    private val stringNormalizer: StringNormalizer by inject()

    private val fileSearchSettings: FileSearchSettings by inject()
    private val contactSearchSettings: ContactSearchSettings by inject()
    private val calendarSearchSettings: CalendarSearchSettings by inject()
    private val shortcutSearchSettings: ShortcutSearchSettings by inject()
    private val searchUiSettings: SearchUiSettings by inject()
    private val searchFilterSettings: SearchFilterSettings by inject()

    val launchOnEnter = searchUiSettings.launchOnEnter
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val webWithSift = searchUiSettings.webWithSift
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val searchService: SearchService by inject()

    val searchQuery = mutableStateOf("")
    val isSearchEmpty = mutableStateOf(true)

    val expandedCategory = mutableStateOf<SearchCategory?>(null)

    /** The results of all kinds but the tools. The lists below are the same ones by kind. */
    internal val rankedResults = mutableStateOf(RankedResults("", emptyList()))

    val appResults = mutableStateListOf<Application>()
    val appShortcutResults = mutableStateListOf<AppShortcut>()
    val fileResults = mutableStateListOf<File>()
    val contactResults = mutableStateListOf<Contact>()
    val calendarResults = mutableStateListOf<CalendarEvent>()
    val websiteResults = mutableStateListOf<Website>()
    val calculatorResults = mutableStateListOf<Calculator>()
    val unitConverterResults = mutableStateListOf<UnitConverter>()
    val searchActionResults = mutableStateListOf<SearchAction>()

    var previousResults: SearchResults? = null

    val defaultFilters = searchFilterSettings.defaultFilter.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        SearchFilters()
    )
    private val filters = mutableStateOf(defaultFilters.value)

    val bestMatch = mutableStateOf<Searchable?>(null)

    /** By normalizer and label, since normalizing can be slow. Kept until [reset]. */
    private val normalizedLabels = ConcurrentHashMap<Pair<String, String>, String>()

    init {
        search("", forceRestart = true)
        viewModelScope.launch {
            // Matches by tag or label and the lock action are only read when a search starts, so
            // run it again, or apps of a locked private space could stay listed
            profileManager.profileStates.map { it[Profile.Type.Private]?.locked }
                .distinctUntilChanged()
                .drop(1)
                .collect { search(searchQuery.value, forceRestart = true) }
        }
    }

    fun reset() {
        filters.value = defaultFilters.value
        onlyCategory = null
        search("")
        normalizedLabels.clear()
    }

    private var onlyCategory: SearchCategory? = null

    /** Searches only [category], or with the default filters again once it is null. */
    fun searchOnly(query: String, category: SearchCategory?) {
        if (category == onlyCategory) return search(query)
        onlyCategory = category
        // Results of another kind don't count as results for what is typed
        rankedResults.value = RankedResults("", emptyList())
        val default = defaultFilters.value
        filters.value = if (category == null) default else SearchFilters(
            allowNetwork = default.allowNetwork,
            hiddenItems = default.hiddenItems,
            apps = category == SearchCategory.Apps,
            websites = category == SearchCategory.Website,
            files = category == SearchCategory.Files,
            shortcuts = category == SearchCategory.Shortcuts,
            contacts = category == SearchCategory.Contacts,
            events = category == SearchCategory.Calendar,
            tools = category == SearchCategory.Calculator || category == SearchCategory.UnitConverter,
        )
        search(query, forceRestart = true)
    }

    private var searchJob: Job? = null
    fun search(typed: String, forceRestart: Boolean = false) {
        // A space at the end must not change what is found
        val query = typed.trim()
        if (searchQuery.value == query && !forceRestart) return
        if (query.isEmpty() && searchQuery.value.isNotEmpty()) {
            filters.value = defaultFilters.value
        }
        searchQuery.value = query
        isSearchEmpty.value = query.isEmpty()

        val filters = filters.value

        if (filters.enabledCategories == 1) {
            expandedCategory.value = when {
                filters.apps -> SearchCategory.Apps
                filters.events -> SearchCategory.Calendar
                filters.contacts -> SearchCategory.Contacts
                filters.files -> SearchCategory.Files
                filters.websites -> SearchCategory.Website
                filters.shortcuts -> SearchCategory.Shortcuts
                else -> null
            }
        } else {
            expandedCategory.value = null
        }

        try {
            searchJob?.cancel()
        } catch (_: CancellationException) {
        }

        if (query.isEmpty()) {
            previousResults = null
            bestMatch.value = null
            rankedResults.value = RankedResults("", emptyList())
            showByKind(emptyList())
            calculatorResults.clear()
            unitConverterResults.clear()
            searchActionResults.clear()
            return
        }

        val category = onlyCategory
        searchJob = viewModelScope.launch {
            val hiddenItemKeys = if (!filters.hiddenItems) searchableRepository.getKeys(
                maxVisibility = VisibilityLevel.Hidden,
            ) else flowOf(emptyList())
            combine(
                searchService.search(
                    query,
                    filters = filters,
                    previousResults,
                ),
                hiddenItemKeys,
                profileManager.profiles,
            ) { results, hiddenKeys, profiles ->
                val work = profiles.find { it.type == Profile.Type.Work }?.userHandle
                Triple(results, hiddenKeys.toSet(), work)
            }
                // Not collectLatest, which would start over each time another source answers
                .conflate()
                .collect { (results, hiddenKeys, workUser) ->
                    previousResults = results
                    // Without the apps, the first letters would seem to match nothing
                    if (filters.apps && results.apps == null) return@collect

                    val ranked = withContext(Dispatchers.Default) {
                        rankResults(query, category, results, hiddenKeys, workUser)
                    }

                    rankedResults.value = RankedResults(query, ranked)
                    showByKind(ranked.map { it.item })
                    calculatorResults.updateItems(results.calculators)
                    unitConverterResults.updateItems(results.unitConverters)

                    if (results.searchActions != null) {
                        searchActionResults.updateItems(results.searchActions!!)
                    }

                    val best = bestOf(ranked.map { it.ranked })
                    bestMatch.value = if (!launchOnEnter.value) null
                    else ranked.find { it.ranked === best }?.item ?: searchActionResults.firstOrNull()
                }
        }
    }

    /** Ranks everything in [results] that can be saved, except for the [hiddenKeys]. */
    private suspend fun rankResults(
        query: String,
        category: SearchCategory?,
        results: SearchResults,
        hiddenKeys: Set<String>,
        workUser: UserHandle?,
    ): List<RankedResult> {
        val items: List<SavableSearchable> = listOf<List<SavableSearchable>?>(
            results.apps,
            results.contacts,
            results.shortcuts,
            results.calendars,
            results.files,
            results.websites,
        ).flatMap { it.orEmpty() }
            .filter { it.key !in hiddenKeys }
            .distinctBy { it.key }
        // The database takes at most 999 keys at once
        val weights = items.map { it.key }.chunked(999).fold(emptyMap<String, Double>()) { all, keys ->
            all + searchableRepository.getWeights(keys).first()
        }
        val normalizedQuery = stringNormalizer.normalize(query)
        val chosen = SearchChoices.learned(context, category, normalizedQuery.trim())
        val inputs = items.map {
            val contact = it as? Contact
            RankInput(
                label = normalize(it.labelOverride ?: it.label),
                isApp = it is Application,
                weight = weights[it.key]?.toFloat() ?: 0f,
                isFoundOtherwise = it.key in results.keysByAttribute || contact != null &&
                        matchesPhoneNumber(query, contact.phoneNumbers.map { phone -> phone.number }),
                otherNames = contact?.otherNames.orEmpty().map(::normalize),
                isChosen = it.key == chosen,
            )
        }
        return rank(normalizedQuery, inputs).map {
            val item = items[it.index]
            RankedResult(item, it, workUser != null && (item as? Application)?.user == workUser)
        }
    }

    /** [item] was opened from [query], so it comes first for it from the next search on. */
    internal fun recordChoice(category: SearchCategory?, query: String, item: SavableSearchable) {
        // The apps of a private space leave no trace
        if (query.isBlank() || (item as? Application)?.isPrivate == true) return
        SearchChoices.record(context, category, stringNormalizer.normalize(query.trim()).trim(), item.key)
    }

    private fun normalize(label: String): String =
        normalizedLabels.getOrPut(stringNormalizer.id to label) { stringNormalizer.normalize(label) }

    private fun showByKind(items: List<SavableSearchable>) {
        appResults.updateItems(items.filterIsInstance<Application>())
        appShortcutResults.updateItems(items.filterIsInstance<AppShortcut>())
        contactResults.updateItems(items.filterIsInstance<Contact>())
        calendarResults.updateItems(items.filterIsInstance<CalendarEvent>())
        fileResults.updateItems(items.filterIsInstance<File>())
        websiteResults.updateItems(items.filterIsInstance<Website>())
    }

    val missingCalendarPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.Calendar),
        calendarSearchSettings.providers,
    ) { perm, providers -> !perm && providers.contains("local") }

    fun requestCalendarPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.Calendar)
    }

    fun disableCalendarSearch() {
        calendarSearchSettings.setProviderEnabled("local", false)
    }

    val missingContactsPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.Contacts),
        contactSearchSettings.isProviderEnabled("local")
    ) { perm, enabled -> !perm && enabled }

    fun requestContactsPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.Contacts)
    }

    fun disableContactsSearch() {
        contactSearchSettings.setProviderEnabled("local", false)
    }

    val missingFilesPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.ExternalStorage),
        fileSearchSettings.localFiles
    ) { perm, enabled -> !perm && enabled }

    fun requestFilesPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.ExternalStorage)
    }

    fun disableFilesSearch() {
        fileSearchSettings.setLocalFiles(false)
    }

    val missingAppShortcutPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.AppShortcuts),
        shortcutSearchSettings.enabled,
    ) { perm, enabled -> !perm && enabled }

    fun requestAppShortcutPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.AppShortcuts)
    }

    fun disableAppShortcutSearch() {
        shortcutSearchSettings.setEnabled(false)
    }

    fun expandCategory(category: SearchCategory) {
        expandedCategory.value = category
    }

    /**
     * Merges a list of new items into the current SnapshotStateList.
     * It removes items that are in the current list but not in the new list.
     * Then, it updates existing items or adds new items from the new list.
     *
     * @param T The type of items in the list.
     * @param newItems The list of new items to merge with. If null, an empty list is used.
     */
    private fun <T> SnapshotStateList<T>.updateItems(newItems: List<T>?) {
        clear()
        addAll(newItems ?: emptyList())
    }
}


enum class SearchCategory {
    Apps,
    Calculator,
    Calendar,
    Contacts,
    Files,
    UnitConverter,
    Website,
    Shortcuts,
}