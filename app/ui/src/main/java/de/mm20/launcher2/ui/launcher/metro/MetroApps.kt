package de.mm20.launcher2.ui.launcher.metro

import android.app.Application as AndroidApplication
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.search.StringNormalizer
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.IOException

@Immutable
internal data class MetroApp(val app: Application, val work: Boolean = false, val privateSpace: Boolean = false) {
    val key = app.key
    val name = app.labelOverride ?: app.label
}

internal class MetroApps(application: AndroidApplication) : AndroidViewModel(application), KoinComponent {
    private val appRepository: AppRepository by inject()
    private val searchService: SearchService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val favorites: FavoritesService by inject()
    private val uiSettings: UiSettings by inject()
    private val normalizer: StringNormalizer by inject()

    private val visibleApps = flow {
        appRepository.initialScanComplete.first { it }
        emitAll(searchService.getAllApps().combine(
            searchableRepository.getKeys(maxVisibility = VisibilityLevel.SearchOnly, includeTypes = listOf("app")),
        ) { apps, hidden ->
            val hiddenKeys = hidden.toSet()
            (apps.standardProfileApps.map { MetroApp(it) } +
                    apps.workProfileApps.map { MetroApp(it, work = true) } +
                    apps.privateSpaceApps.map { MetroApp(it, privateSpace = true) })
                .filterNot { it.key in hiddenKeys }
                .associateBy { it.key }
        })
    }.flowOn(Dispatchers.Default).stateIn(
        // Keep the last list while away, so returning home never passes through a loading state.
        viewModelScope, SharingStarted.WhileSubscribed(5_000), null,
    )

    private val layout = MutableStateFlow<List<MetroTileConfig>?>(null)
    private val edits = Channel<(List<MetroTileConfig>) -> List<MetroTileConfig>>(Channel.UNLIMITED)
    private var pendingEdits = 0
    private var lastSaved: List<MetroTileConfig>? = null

    init {
        viewModelScope.launch {
            uiSettings.metroTiles.collect {
                lastSaved = it
                if (pendingEdits == 0) layout.value = it
            }
        }
        // Keep completed edits in gesture order even when a second edit precedes the first write's return.
        viewModelScope.launch {
            for (edit in edits) {
                try {
                    lastSaved = uiSettings.setMetroTiles(edit)
                } catch (e: IOException) {
                    Log.e("Metro", "Could not save tiles", e)
                    Toast.makeText(application, R.string.metro_save_failed, Toast.LENGTH_SHORT).show()
                }
                if (--pendingEdits == 0) layout.value = lastSaved
            }
        }
    }

    fun editTiles(transform: (List<MetroTileConfig>) -> List<MetroTileConfig>): List<MetroTileConfig> {
        val before = layout.value ?: return emptyList()
        val after = transform(before)
        if (after != before) {
            pendingEdits++
            layout.value = after
            edits.trySend(transform)
        }
        return after
    }

    data class Home(val apps: Map<String, MetroApp>, val tiles: List<MetroTileConfig>?)
    val tiles = layout.asStateFlow()
    val home = combine(visibleApps, layout) { apps, tiles -> apps?.let { Home(it, tiles) } }

    data class Finder(val apps: Map<String, MetroApp>, val names: List<FinderName>, val weights: Map<String, Double>)
    @OptIn(ExperimentalCoroutinesApi::class)
    val finder = visibleApps.flatMapLatest { apps ->
        if (apps == null) return@flatMapLatest flowOf(null)
        val names = apps.values.map { app ->
            FinderName(app.key, app.name, normalizer.normalize(app.name).trimStart().lowercase())
        }
        val queries = apps.keys.chunked(999).map(searchableRepository::getWeights)
        val weights = if (queries.isEmpty()) flowOf(emptyMap()) else combine(queries) { chunks ->
            buildMap { chunks.forEach { putAll(it) } }
        }
        weights.map { Finder(apps, names, it) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun setUp(apps: Map<String, MetroApp>) = withContext(Dispatchers.IO) {
        val context = getApplication<AndroidApplication>()
        val candidates = apps.values.filterNot { it.privateSpace || it.app.isPrivate }
        val resolved = resolveDefaults(context, candidates.filter { !it.work })
        val candidateKeys = candidates.mapTo(mutableSetOf()) { it.key }
        val ranked = favorites.getFavorites(includeTypes = listOf("app")).first()
            .map { it.key }.filter { it in candidateKeys }
        val alphabetical = candidates.sortedWith(compareBy<MetroApp> { it.app }.thenBy { it.key }).map { it.key }
        uiSettings.initializeMetroTiles(defaultMetroTiles(resolved, ranked + alphabetical))
    }
}

private fun resolveDefaults(context: Context, personalApps: List<MetroApp>): Map<DefaultTile, String> {
    val packages = personalApps.groupBy { it.app.componentName.packageName }
    val pm = context.packageManager

    fun category(value: String) = Intent(Intent.ACTION_MAIN).addCategory(value)
    fun action(value: String, uri: String? = null) = Intent(value, uri?.let(Uri::parse))
    fun resolve(vararg intents: Intent, defaultPackage: String? = null): String? {
        packages[defaultPackage]?.firstOrNull()?.let { return it.key }
        for (intent in intents) {
            val preferred = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            val matches = listOfNotNull(preferred) + pm.queryIntentActivities(intent, 0)
            for (match in matches) {
                val activity = match.activityInfo ?: continue
                val apps = packages[activity.packageName] ?: continue
                return (apps.firstOrNull { it.app.componentName.className == activity.name } ?: apps.first()).key
            }
        }
        return null
    }

    val slots = mapOf(
        DefaultTile.Messages to resolve(
            category(Intent.CATEGORY_APP_MESSAGING), action(Intent.ACTION_SENDTO, "smsto:"),
            defaultPackage = Telephony.Sms.getDefaultSmsPackage(context),
        ),
        DefaultTile.Phone to resolve(
            action(Intent.ACTION_DIAL), defaultPackage = context.getSystemService<TelecomManager>()?.defaultDialerPackage,
        ),
        DefaultTile.Camera to resolve(action(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
        DefaultTile.Maps to resolve(category(Intent.CATEGORY_APP_MAPS), action(Intent.ACTION_VIEW, "geo:0,0")),
        DefaultTile.Browser to resolve(
            action(Intent.ACTION_VIEW, "https://example.com").addCategory(Intent.CATEGORY_BROWSABLE),
            category(Intent.CATEGORY_APP_BROWSER),
        ),
        DefaultTile.Calendar to resolve(category(Intent.CATEGORY_APP_CALENDAR), action(Intent.ACTION_VIEW, "${CalendarContract.CONTENT_URI}/time")),
        DefaultTile.Weather to resolve(category(Intent.CATEGORY_APP_WEATHER)),
        DefaultTile.Music to resolve(category(Intent.CATEGORY_APP_MUSIC), action(MediaStore.INTENT_ACTION_MUSIC_PLAYER)),
        DefaultTile.Tasks to packages["org.tasks"]?.firstOrNull()?.key,
        DefaultTile.Clock to resolve(action(AlarmClock.ACTION_SHOW_ALARMS), action(AlarmClock.ACTION_SET_ALARM)),
        DefaultTile.Mail to resolve(category(Intent.CATEGORY_APP_EMAIL), action(Intent.ACTION_SENDTO, "mailto:")),
        DefaultTile.Gallery to resolve(category(Intent.CATEGORY_APP_GALLERY), Intent(Intent.ACTION_VIEW).setType("image/*")),
        DefaultTile.Notes to resolve(action(Intent.ACTION_CREATE_NOTE)),
    )
    return slots.mapNotNull { (slot, key) -> key?.let { slot to it } }.toMap()
}
