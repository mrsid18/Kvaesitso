package de.mm20.launcher2.ui.launcher.metro

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.calendar.openAgendaEntry
import de.mm20.launcher2.calendar.providers.PluginCalendarEvent
import de.mm20.launcher2.calendar.providers.TasksCalendarEvent
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.preferences.TimeFormat
import de.mm20.launcher2.preferences.search.CalendarSearchSettings
import de.mm20.launcher2.preferences.ui.LocaleSettings
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.currentKoinScope
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@Immutable
internal data class MetroProviders(
    val androidCalendarPackages: Set<String> = emptySet(),
    val androidTasksPackages: Set<String> = emptySet(),
    val calendarPackages: Set<String> = emptySet(),
    val taskPackages: Set<String> = emptySet(),
    val messagingPackages: Set<String> = emptySet(),
    val weatherPackages: Set<String> = emptySet(),
    val calendarAllowed: Boolean = false,
    val tasksAllowed: Boolean = false,
    val now: Long = 0L,
    val zone: ZoneId = ZoneOffset.UTC,
    val twelveHour: Boolean = false,
    val timePattern: String = "HH:mm",
    val events: List<MetroCalendarEntry> = emptyList(),
)

@Immutable
internal data class MetroCalendarEntry(private val event: CalendarEvent, val packageName: String?) {
    val key = "${event.key}:${event.startTime ?: event.endTime}"
    val title = event.labelOverride ?: event.label
    val startTime = event.startTime
    val endTime = event.endTime
    val allDay = event.allDay
    val isTask = event.isTask
    val isCompleted = event.isCompleted == true
    val dueTime = endTime.takeIf { isTask && it > 0 }

    fun open(context: Context, calendarPackage: String? = null): Boolean =
        event.openAgendaEntry(context, calendarPackage)
}

private const val TasksPackage = "org.tasks"

@Composable
internal fun metroProviders(visible: Boolean, personalPackages: Set<String>): MetroProviders {
    val context = LocalContext.current.applicationContext
    val locale = LocalConfiguration.current.locales[0]
    val owner = LocalLifecycleOwner.current
    val koin = currentKoinScope()
    return produceState(MetroProviders(), visible, personalPackages, context, owner, locale, koin) {
        if (!visible) return@produceState
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val time = combine(
                context.metroEvents(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED),
                koin.get<LocaleSettings>().timeFormat,
            ) { _, format ->
                val twelveHour = when (format) {
                    TimeFormat.System -> !DateFormat.is24HourFormat(context)
                    TimeFormat.TwelveHour -> true
                    TimeFormat.TwentyFourHour -> false
                }
                Triple(System.currentTimeMillis(), ZoneId.systemDefault(), twelveHour)
            }.flowOn(Dispatchers.IO).shareIn(this, SharingStarted.Lazily, replay = 1)
            launch {
                val patterns = withContext(Dispatchers.IO) {
                    DateFormat.getBestDateTimePattern(locale, "hm") to DateFormat.getBestDateTimePattern(locale, "Hm")
                }
                time.collect { (now, zone, twelveHour) ->
                    value = value.copy(now = now, zone = zone, twelveHour = twelveHour,
                        timePattern = if (twelveHour) patterns.first else patterns.second)
                }
            }
            if (personalPackages.isEmpty()) {
                value = value.copy(androidCalendarPackages = emptySet(), androidTasksPackages = emptySet(), calendarPackages = emptySet(), taskPackages = emptySet(),
                    messagingPackages = emptySet(), weatherPackages = emptySet(), events = emptyList())
                return@repeatOnLifecycle
            }
            val installed = withContext(Dispatchers.IO) { context.metroInstalledProviders(personalPackages) }
            val taskPackages = if (installed.tasks) setOf(TasksPackage) else emptySet()
            value = value.copy(androidCalendarPackages = installed.calendar, androidTasksPackages = taskPackages,
                messagingPackages = installed.messaging, weatherPackages = installed.weather)

            val permissions = koin.get<PermissionsManager>()
            val plugins = koin.get<PluginRepository>().findMany(type = PluginType.Calendar, enabled = true).map { list ->
                list.filter { it.packageName in personalPackages }.associate { it.authority to it.packageName }
            }.distinctUntilChanged()
            val calendarSettings = koin.get<CalendarSearchSettings>()
            val hidden = koin.get<SavableSearchableRepository>().getKeys(
                includeTypes = listOf("calendar", "tasks.org", "plugin.calendar"), maxVisibility = VisibilityLevel.SearchOnly,
            )
            val calendarRepo = koin.get<CalendarRepository>()
            combine(
                permissions.hasPermission(PermissionGroup.Calendar), permissions.hasPermission(PermissionGroup.Tasks),
                plugins, calendarSettings.excludedCalendars,
            ) { _, _, pluginPackages, excluded ->
                AgendaSources(
                    permissions.checkPermissionOnce(PermissionGroup.Calendar), permissions.checkPermissionOnce(PermissionGroup.Tasks),
                    pluginPackages, excluded.toList(),
                )
            }.distinctUntilChanged().flowOn(Dispatchers.IO).collectLatest { sources ->
                val calendar = sources.calendarAllowed && installed.calendar.isNotEmpty()
                val tasks = sources.tasksAllowed && installed.tasks
                val packageSet = sources.pluginPackages.values.toSet()
                val retained = value.events.filter {
                    when (it.packageName) {
                        null -> calendar
                        TasksPackage -> tasks
                        else -> it.packageName in packageSet
                    }
                }
                fun publish(entries: List<MetroCalendarEntry>) {
                    value = value.copy(calendarAllowed = sources.calendarAllowed, tasksAllowed = sources.tasksAllowed,
                        calendarPackages = installed.calendar + packageSet,
                        taskPackages = taskPackages + entries.filter { it.isTask }.mapNotNull { it.packageName }, events = entries)
                }
                publish(retained)
                if (!calendar && !tasks && packageSet.isEmpty()) return@collectLatest

                val uris = buildList {
                    if (calendar) add(CalendarContract.CONTENT_URI)
                    if (tasks) add("content://$TasksPackage".toUri())
                    sources.pluginPackages.keys.forEach { add(Uri.Builder().scheme("content").authority(it).build()) }
                }
                val day = time.map { (now, zone, _) -> Instant.ofEpochMilli(now).atZone(zone).toLocalDate() to zone }
                    .distinctUntilChanged()
                val entries = combine(day, context.agendaChanges(uris)) { dayWithZone, _ -> dayWithZone }
                    .conflate().map { (date, zone) ->
                        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
                        val to = date.plusDays(14).atStartOfDay(zone).toInstant().toEpochMilli()
                        calendarRepo.findAgenda(from, to, calendar, tasks, sources.pluginPackages.keys, sources.excluded)
                            .map { event ->
                                val pkg = when (event) {
                                    is TasksCalendarEvent -> TasksPackage
                                    is PluginCalendarEvent -> sources.pluginPackages[event.authority]
                                    else -> null
                                }
                                event.key to MetroCalendarEntry(event, pkg)
                            }
                    }
                combine(entries, hidden) { records, hiddenKeys ->
                    val hiddenSet = hiddenKeys.toSet()
                    records.mapNotNull { (key, entry) -> entry.takeUnless { key in hiddenSet } }
                }.flowOn(Dispatchers.IO).collect { publish(it) }
            }
        }
    }.value
}

private data class AgendaSources(
    val calendarAllowed: Boolean,
    val tasksAllowed: Boolean,
    val pluginPackages: Map<String, String>,
    val excluded: List<String>,
)

private data class InstalledProviders(
    val calendar: Set<String>,
    val tasks: Boolean,
    val messaging: Set<String>,
    val weather: Set<String>,
)

private fun Context.metroInstalledProviders(personalPackages: Set<String>): InstalledProviders {
    fun packages(vararg intents: Intent) = intents.flatMap { intent ->
        packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
    }.filterTo(mutableSetOf()) { it in personalPackages }

    fun category(name: String) = Intent(Intent.ACTION_MAIN).addCategory(name)
    val calendar = packages(category(Intent.CATEGORY_APP_CALENDAR),
        Intent(Intent.ACTION_VIEW, "${CalendarContract.CONTENT_URI}/time".toUri()),
        Intent(Intent.ACTION_VIEW, CalendarContract.Events.CONTENT_URI.buildUpon().appendPath("0").build()))
    val tasks = TasksPackage in personalPackages && packageManager.resolveContentProvider(TasksPackage, 0) != null
    return InstalledProviders(calendar - TasksPackage, tasks,
        packages(category(Intent.CATEGORY_APP_MESSAGING), category(Intent.CATEGORY_APP_EMAIL),
            Intent(Intent.ACTION_SENDTO, "smsto:test".toUri()), Intent(Intent.ACTION_SENDTO, "mailto:test@example.invalid".toUri())),
        packages(category(Intent.CATEGORY_APP_WEATHER)),
    )
}

private fun Context.agendaChanges(uris: List<Uri>) = callbackFlow {
    val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) { trySend(Unit) }
    }
    for (uri in uris) {
        try {
            contentResolver.registerContentObserver(uri, true, observer)
        } catch (_: SecurityException) {
            // The provider disappeared or permission was revoked during registration.
        } catch (_: IllegalArgumentException) {
        }
    }
    trySend(Unit)
    awaitClose { contentResolver.unregisterContentObserver(observer) }
}.conflate()
