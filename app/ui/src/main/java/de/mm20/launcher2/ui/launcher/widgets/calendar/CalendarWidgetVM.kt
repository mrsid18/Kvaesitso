package de.mm20.launcher2.ui.launcher.widgets.calendar

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.calendar.TasksAccess
import de.mm20.launcher2.calendar.TasksEditor
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.TimeFormat
import de.mm20.launcher2.ui.launcher.changesOf
import de.mm20.launcher2.ui.launcher.localized
import de.mm20.launcher2.ui.launcher.open
import de.mm20.launcher2.ui.launcher.openCalendarAt
import de.mm20.launcher2.ui.launcher.pages.PageLauncher
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.CalendarWidgetConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

/** One per widget, as each has its own settings and picked day. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class CalendarWidgetVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val calendarRepository: CalendarRepository by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val tasksEditor: TasksEditor by inject()
    private val launcher = PageLauncher()

    private val config = MutableStateFlow<CalendarWidgetConfig?>(null)

    fun updateWidget(widget: CalendarWidget) {
        config.value = widget.config
    }

    /** Looked at by the minute while the widget is watched, and right away when it is watched again. */
    val today: StateFlow<LocalDate> = flow {
        while (true) {
            emit(LocalDate.now())
            delay(60_000 - System.currentTimeMillis() % 60_000)
        }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), LocalDate.now())

    /** The day picked in the strip, see [pickedDay]. */
    var picked by mutableStateOf<LocalDate?>(null)

    private val calendarGranted = permissionsManager.hasPermission(PermissionGroup.Calendar)
    private val tasksGranted = permissionsManager.hasPermission(PermissionGroup.Tasks)

    /** What the widget lacks access to. */
    val missingPermissions: StateFlow<List<PermissionGroup>> = combine(calendarGranted, tasksGranted) { calendar, _ ->
        listOfNotNull(
            PermissionGroup.Calendar.takeIf { !calendar },
            PermissionGroup.Tasks.takeIf { tasksEditor.access() == TasksAccess.NeedsPermission },
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    /** Counts up to read the calendar and tasks again. */
    private val reloads = MutableStateFlow(0)

    /** A box that was ticked, until the tasks say the same. */
    private data class Tick(val done: Boolean, val due: Long)

    private val ticks = MutableStateFlow<Map<String, Tick>>(emptyMap())

    /** Of the last read, to open or change them by their key. */
    @Volatile
    private var items: Map<String, CalendarEvent> = emptyMap()

    private val hidden = searchableRepository.getKeys(
        includeTypes = listOf("calendar", "tasks.org", "plugin.calendar"),
        maxVisibility = VisibilityLevel.SearchOnly,
        limit = 9999,
    ).map { it.toSet() }

    private val found: Flow<List<CalendarEvent>> = combine(
        today, config.filterNotNull(), calendarGranted, tasksGranted,
    ) { today, config, _, _ -> today to config }.flatMapLatest { (today, config) ->
        val events = combine(
            context.changesOf(CalendarContract.CONTENT_URI), context.changesOf("content://org.tasks.api/v0/tasks".toUri()), reloads,
        ) { _, _, _ -> }.debounce(100.milliseconds).flatMapLatest {
            val zone = ZoneId.systemDefault()
            calendarRepository.findMany(
                from = today.atStartOfDay(zone).toInstant().toEpochMilli(),
                to = today.plusDays(PLAN_DAYS.toLong()).atStartOfDay(zone).toInstant().toEpochMilli() - 1,
                excludeAllDayEvents = !config.allDayEvents,
                excludeCalendars = excludedCalendars(config),
            )
        }
        combine(events, hidden) { list, hidden ->
            list.filter { isShown(it.key, it.isCompleted == true, config, hidden) }
        }
    }.catch { emit(emptyList()) }.onEach { list ->
        items = list.associateBy { it.key }
        ticks.update { all ->
            // A repeating task isn't done after it was completed, but due on another day
            all.filter { (key, tick) -> items[key]?.let { it.isCompleted != tick.done && it.endTime == tick.due } == true }
        }
    }

    /** Today and the next six days, null while loading. */
    val week: StateFlow<List<PlanDay>?> = combine(today, found, ticks) { today, found, ticks ->
        val zone = ZoneId.systemDefault()
        fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
        val (tasks, events) = found.partition { it.isTask }
        planWeek(
            today,
            events.mapNotNull {
                val start = it.startTime ?: return@mapNotNull null
                PlanEvent(it.key, it.labelOverride ?: it.label, local(start), local(it.endTime), it.allDay)
            },
            tasks.map {
                PlanTodo(it.key, it.labelOverride ?: it.label, local(it.endTime).toLocalDate(), ticks[it.key]?.done ?: (it.isCompleted == true))
            },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** Ticks [todo] off, or back on. False if that failed. Opens it instead if it is from an app that can't be changed. */
    suspend fun toggle(context: Context, todo: PlanTodo): Boolean {
        val task = items[todo.key] ?: return true
        if (!tasksEditor.canEdit(task)) {
            open(context, todo.key)
            return true
        }
        // Completing a repeating task twice would skip a date
        if (todo.key in ticks.value) return true
        val done = !todo.done
        ticks.update { it + (todo.key to Tick(done, task.endTime)) }
        // Goes on if the page is left meanwhile, so that a failure is undone
        return viewModelScope.async {
            tasksEditor.setCompleted(task, done).also { changed ->
                if (changed) reloads.value++ else ticks.update { it - todo.key }
            }
        }.await()
    }

    fun requestPermission(activity: AppCompatActivity, group: PermissionGroup) {
        permissionsManager.requestPermission(activity, group)
    }

    fun open(context: Context, key: String) {
        items[key]?.let { launcher.launch(context, it) }
    }

    private fun millis(date: LocalDate, time: LocalTime) = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun openCalendar(context: Context, date: LocalDate) {
        context.openCalendarAt(millis(date, LocalTime.NOON))
    }

    fun createEvent(context: Context, date: LocalDate) {
        context.open(
            Intent(Intent.ACTION_EDIT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, millis(date, LocalTime.NOON))
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, millis(date, LocalTime.of(13, 0)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Resolved per read, so that a language change applies without a restart. */
    fun strings(): EventStrings = ResourceEventStrings(context.localized(), DateFormat.is24HourFormat(context))

    private class ResourceEventStrings(context: Context, is24Hour: Boolean) : EventStrings {
        private val res = context.resources
        private val locale = Locale.getDefault()
        private val timeFormat = TimeFormat(locale, is24Hour)

        override val allDay: String = res.getString(R.string.minimal_plans_all_day)
        override fun until(time: String): String = res.getString(R.string.minimal_plans_until, time)
        override fun shortTime(time: LocalTime): String =
            DateTimeFormatter.ofPattern(timeFormat.pattern.replace("a", "").trim { it.isWhitespace() || it == '\u202F' }, locale).format(time)
    }
}
