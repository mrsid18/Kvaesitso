package de.mm20.launcher2.ui.launcher.pages.plans

import de.mm20.launcher2.ui.launcher.pages.PageLauncher
import de.mm20.launcher2.ui.launcher.open
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.calendar.TasksAccess
import de.mm20.launcher2.calendar.TasksEditor
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.notes.DailyNotes
import de.mm20.launcher2.ui.launcher.notes.Jot
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Data for the page with the week and the notes of today. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class PlansVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val calendarRepository: CalendarRepository by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val tasksEditor: TasksEditor by inject()
    private val launcher = PageLauncher()
    private val dailyNotes = DailyNotes(context)

    /** Counts up to read the calendar and tasks again. */
    private val reloads = MutableStateFlow(0)

    private val calendarGranted = permissionsManager.hasPermission(PermissionGroup.Calendar)
    private val tasksGranted = permissionsManager.hasPermission(PermissionGroup.Tasks)

    private val _tasksAccess = MutableStateFlow(tasksEditor.access())
    val tasksAccess: StateFlow<TasksAccess> = _tasksAccess

    /** The time, by the minute. Only runs while the page is watched. */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            emit(currentMinute())
            delay(1.minutes)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), currentMinute())

    private fun currentMinute() = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)

    // ---- Week ----

    private fun changesOf(uri: Uri): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            context.contentResolver.registerContentObserver(uri, true, observer)
        } catch (e: SecurityException) {
            // No such app, or no access to it: the permission flow restarts this
        }
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    /** A box that was ticked, until the tasks say the same. */
    private data class Tick(val done: Boolean, val due: Long)

    private val ticks = MutableStateFlow<Map<String, Tick>>(emptyMap())

    /** Of the last read, to open or change them by their key. */
    @Volatile
    private var items: Map<String, CalendarEvent> = emptyMap()

    private val found: Flow<List<CalendarEvent>> = combine(
        now.map { it.toLocalDate() }.distinctUntilChanged(),
        calendarGranted, tasksGranted,
    ) { today, _, _ -> today }.flatMapLatest { today ->
        combine(
            changesOf(CalendarContract.CONTENT_URI), changesOf("content://org.tasks.api/v0/tasks".toUri()), reloads,
        ) { _, _, _ -> }.debounce(100.milliseconds).flatMapLatest {
            val zone = ZoneId.systemDefault()
            calendarRepository.findMany(
                from = today.atStartOfDay(zone).toInstant().toEpochMilli(),
                to = today.plusDays(PLAN_DAYS.toLong()).atStartOfDay(zone).toInstant().toEpochMilli() - 1,
            )
        }
    }.catch { emit(persistentListOf()) }.onEach { list ->
        items = list.associateBy { it.key }
        ticks.update { all ->
            // A repeating task isn't done after it was completed, but due on another day
            all.filter { (key, tick) -> items[key]?.let { it.isCompleted != tick.done && it.endTime == tick.due } == true }
        }
    }

    /** Today and the next six days, null while loading. */
    val week: StateFlow<List<PlanDay>?> = combine(
        now.map { it.toLocalDate() }.distinctUntilChanged(), found, ticks,
    ) { today, found, ticks ->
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
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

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

    /** Saves a to-do for [due]. False if that failed. */
    suspend fun addTodo(title: String, due: LocalDate): Boolean =
        tasksEditor.create(title, due).also { if (it) reloads.value++ }

    // ---- Notes ----

    private val _hasVault = MutableStateFlow(true)
    val hasVault: StateFlow<Boolean> = _hasVault

    private val _notes = MutableStateFlow<List<Jot>?>(null)

    /** What was jotted today, null while loading or if it can't be read. */
    val notes: StateFlow<List<Jot>?> = _notes

    private suspend fun readNotes() = withContext(Dispatchers.IO) {
        _hasVault.value = dailyNotes.hasVault
        _notes.value = dailyNotes.read(LocalDateTime.now())
    }

    suspend fun addNote(text: String): Boolean {
        val at = LocalDateTime.now()
        val added = withContext(Dispatchers.IO) { dailyNotes.append(at, Jot(at.toLocalTime(), text)) }
        readNotes()
        return added
    }

    suspend fun setVault(tree: Uri): Boolean {
        val isVault = withContext(Dispatchers.IO) { dailyNotes.setVault(tree) }
        readNotes()
        return isVault
    }

    // ---- Access ----

    /** Reads again what doesn't tell about its changes. */
    fun refresh() {
        _tasksAccess.value = tasksEditor.access()
        reloads.value++
        viewModelScope.launch { readNotes() }
    }

    /** What the week lacks access to, null if nothing. */
    val missingPermission: StateFlow<PermissionGroup?> = combine(calendarGranted, tasksAccess) { calendar, tasks ->
        when {
            !calendar -> PermissionGroup.Calendar
            tasks == TasksAccess.NeedsPermission -> PermissionGroup.Tasks
            else -> null
        }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun requestPermission(activity: AppCompatActivity, group: PermissionGroup) {
        permissionsManager.requestPermission(activity, group)
    }

    // ---- Opening ----

    fun open(context: Context, key: String) {
        items[key]?.let { launcher.launch(context, it) }
    }

    fun openCalendar(context: Context, date: LocalDate) {
        val at = date.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").also { ContentUris.appendId(it, at) }.build()
        context.open(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openTasks(context: Context) {
        context.packageManager.getLaunchIntentForPackage("org.tasks")?.let { context.open(it) }
    }

    /** Opens the note of today in Obsidian. False if it can't be opened. */
    suspend fun openNotes(context: Context): Boolean {
        val uri = withContext(Dispatchers.IO) { dailyNotes.openUri(LocalDateTime.now()) } ?: return false
        return context.open(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---- Words ----

    /** Resolved per read, so that a language change applies without a restart. */
    fun strings(): PlansStrings {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.getDefault()) }
        return ResourcePlansStrings(context.createConfigurationContext(config), DateFormat.is24HourFormat(context))
    }

    private class ResourcePlansStrings(context: Context, private val is24Hour: Boolean) : PlansStrings {
        private val res = context.resources
        private val locale = Locale.getDefault()
        private val timePattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hma")

        override val today: String = res.getString(R.string.minimal_plans_today)
        override val allDay: String = res.getString(R.string.minimal_plans_all_day)

        // Not formatted, so that the placeholders stay for sentence()
        override val has: String = res.getString(R.string.minimal_plans_has)
        override val hasBoth: String = res.getString(R.string.minimal_plans_has_both)
        override val clear: String = res.getString(R.string.minimal_plans_clear)
        override val isFirst: String = res.getString(R.string.minimal_brief_first_at)
        override val isNext: String = res.getString(R.string.minimal_plans_next)
        override val isAt: String = res.getString(R.string.minimal_brief_at)
        override val jotted: String = res.getString(R.string.minimal_plans_jotted)
        override val jottedNone: String = res.getString(R.string.minimal_plans_jotted_none)

        override fun until(time: String): String = res.getString(R.string.minimal_plans_until, time)
        override fun weekday(date: LocalDate): String = DateTimeFormatter.ofPattern("EEEE", locale).format(date)

        // Like the home clock: the locale's best pattern, lowercase am/pm
        override fun time(time: LocalTime): String {
            val text = DateTimeFormatter.ofPattern(timePattern, locale).format(time)
            return if (is24Hour) text else text.lowercase(locale)
        }

        override fun shortTime(time: LocalTime): String =
            DateTimeFormatter.ofPattern(timePattern.replace("a", "").trim { it.isWhitespace() || it == ' ' }, locale).format(time)

        private fun count(plural: Int, count: Int): String {
            val word = if (count == 1) res.getString(R.string.minimal_plans_one)
            else res.getStringArray(R.array.minimal_brief_numbers).getOrNull(count - 2) ?: count.toString()
            return res.getQuantityString(plural, count, word)
        }

        override fun events(count: Int): String = count(R.plurals.minimal_plans_events, count)
        override fun todos(count: Int): String = count(R.plurals.minimal_plans_todos, count)
        override fun notes(count: Int): String = count(R.plurals.minimal_plans_note_count, count)
    }
}
