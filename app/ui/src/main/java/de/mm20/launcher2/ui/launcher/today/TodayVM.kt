package de.mm20.launcher2.ui.launcher.today

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.icu.util.LocaleData
import android.icu.util.ULocale
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.MeasurementSystem
import de.mm20.launcher2.preferences.ui.LocaleSettings
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.open
import de.mm20.launcher2.weather.Forecast
import de.mm20.launcher2.weather.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

/** A run of text in the sentence. Parts with [onTap] are drawn bold and open something. */
@Immutable
data class BriefPart(val text: String, val onTap: ((Context) -> Unit)? = null, val icon: BriefIcon? = null)

/** What the calendar is asked for: [day] and the one after, in [zone]. */
internal data class EventQuery(val day: LocalDate, val zone: ZoneId) {
    constructor(time: ZonedDateTime) : this(time.toLocalDate(), time.zone)

    val from: Long get() = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val to: Long get() = day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
}

/** The sentence about today, the same for every layout that shows it. */
@Composable
fun rememberBrief(): List<BriefPart> {
    val vm: TodayVM = viewModel()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val brief by vm.brief.collectAsStateWithLifecycle()
    return brief
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class TodayVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val calendarRepository: CalendarRepository by inject()
    private val weatherRepository: WeatherRepository by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val localeSettings: LocaleSettings by inject()

    private val refreshes = MutableStateFlow(0)

    /** Once at the start, then when the clock moves or is changed. A delay would stand still during sleep. */
    private val clock: Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(Unit)
            }
        }
        ContextCompat.registerReceiver(
            context, receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private val time: Flow<ZonedDateTime> = combine(clock, refreshes) { _, _ ->
        ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES)
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    private fun <T> Flow<T>.safe(default: T): Flow<T> = catch { emit(default) }.onStart { emit(default) }

    private val events = time.map { EventQuery(it) }.distinctUntilChanged().flatMapLatest {
        calendarRepository.findMany(from = it.from, to = it.to)
    }.safe<List<CalendarEvent>>(emptyList())

    private val nextAlarm: Flow<Long?> = callbackFlow {
        val manager = context.getSystemService<AlarmManager>()
        trySend(manager?.nextAlarmClock?.triggerTime)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(manager?.nextAlarmClock?.triggerTime)
            }
        }
        ContextCompat.registerReceiver(
            context, receiver,
            IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        awaitClose { context.unregisterReceiver(receiver) }
    }.safe(null)

    private val fahrenheit = localeSettings.measurementSystem.map {
        it == MeasurementSystem.UnitedStates || (it == MeasurementSystem.System && isAtLeastApiLevel(28) &&
                LocaleData.getMeasurementSystem(ULocale.getDefault()) == LocaleData.MeasurementSystem.US)
    }.safe(false)

    private class Sources(
        val events: List<CalendarEvent>,
        val calendarGranted: Boolean,
        val forecasts: List<Forecast>,
        val alarm: Long?,
        val fahrenheit: Boolean,
    )

    @Suppress("UNCHECKED_CAST")
    private val sources: Flow<Sources> = combine(
        listOf<Flow<Any?>>(
            events,
            permissionsManager.hasPermission(PermissionGroup.Calendar).safe(false),
            weatherRepository.getForecasts().safe<List<Forecast>>(emptyList()),
            nextAlarm,
            fahrenheit,
        )
    ) { v ->
        Sources(
            v[0] as List<CalendarEvent>, v[1] as Boolean, v[2] as List<Forecast>, v[3] as Long?, v[4] as Boolean,
        )
    }.debounce(150.milliseconds) // let fast sources settle, so the first sentence isn't half-filled

    /** The sentence for the current time. Empty until the first data arrives. */
    val brief: StateFlow<List<BriefPart>> = combine(sources, time) { s, t ->
        // Resolved per sentence, so that a language change applies without a restart
        val strings = ResourceBriefStrings(localizedContext())
        buildBrief(inputOf(s, t), strings).map { BriefPart(it.text, actionOf(it.target, s), it.icon) }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Builds the sentence anew, for what no broadcast tells. */
    fun refresh() {
        refreshes.update { it + 1 }
    }

    private fun isTimed(e: CalendarEvent) = !e.isTask && !e.allDay && e.startTime != null

    private fun localizedContext(): Context {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.getDefault()) }
        return context.createConfigurationContext(config)
    }

    private class ResourceBriefStrings(context: Context) : BriefStrings {
        private val res = context.resources
        private val locale = Locale.getDefault()

        override fun template(text: BriefText): String = res.getString(
            when (text) {
                BriefText.CalendarWord -> R.string.minimal_brief_calendar_word
                BriefText.RunsUntil -> R.string.minimal_brief_runs_until
                BriefText.IsFirstAt -> R.string.minimal_brief_first_at
                BriefText.IsAt -> R.string.minimal_brief_at
                BriefText.TomorrowStartsAt -> R.string.minimal_brief_tomorrow
                BriefText.NothingElse -> R.string.minimal_brief_nothing_else
                BriefText.RainUntil -> R.string.minimal_brief_rain_until
                BriefText.SnowUntil -> R.string.minimal_brief_snow_until
                BriefText.RainFrom -> R.string.minimal_brief_rain_from
                BriefText.SnowFrom -> R.string.minimal_brief_snow_from
                BriefText.HighToday -> R.string.minimal_brief_high
                BriefText.Outside -> R.string.minimal_brief_outside
                BriefText.OutsideWithCondition -> R.string.minimal_brief_outside_condition
                BriefText.AlarmSet -> R.string.minimal_brief_alarm
            }
        )

        // Without arguments, so that the placeholders stay for fill()
        override fun dueToday(count: Int): String = res.getQuantityString(R.plurals.minimal_brief_due_today, count)

        override fun tasks(count: Int): String {
            val number = res.getStringArray(R.array.minimal_brief_numbers).getOrNull(count - 2) ?: count.toString()
            return res.getQuantityString(R.plurals.minimal_brief_tasks, count, number)
                .replaceFirstChar { it.uppercase(locale) }
        }

        // Like the home clock: the locale's best pattern, lowercase am/pm
        override fun time(time: LocalTime, is24Hour: Boolean): String {
            val pattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hma")
            val text = DateTimeFormatter.ofPattern(pattern, locale).format(time)
            return if (is24Hour) text else text.lowercase(locale)
        }
    }

    private fun inputOf(s: Sources, t: ZonedDateTime): BriefInput {
        val zone = t.zone
        fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
        return BriefInput(
            at = t.toLocalDateTime(),
            is24Hour = DateFormat.is24HourFormat(context),
            events = s.events.filter(::isTimed)
                .map { BriefEvent(it.label, local(it.startTime!!), local(it.endTime)) },
            calendarGranted = s.calendarGranted,
            tasks = s.events.filter { it.isTask && it.isCompleted != true }
                .map { BriefTask(it.label, local(it.endTime)) },
            hours = s.forecasts.map {
                BriefHour(
                    time = local(it.timestamp),
                    wet = it.icon in WET_ICONS,
                    snow = it.icon == Forecast.SNOW || it.icon == Forecast.SLEET,
                    kelvin = maxOf(it.temperature, it.maxTemp ?: it.temperature),
                    icon = if (it.icon == Forecast.UNKNOWN) null else BriefIcon(it.icon, it.night),
                    condition = it.condition,
                )
            },
            fahrenheit = s.fahrenheit,
            alarm = s.alarm?.let(::local),
        )
    }

    private fun actionOf(target: BriefTarget, s: Sources): ((Context) -> Unit)? = when (target) {
        BriefTarget.None -> null
        BriefTarget.Calendar -> ::openCalendar

        BriefTarget.Weather -> s.forecasts.firstOrNull()?.let { forecast ->
            val intent = when {
                forecast.providerUrl.isNotBlank() -> Intent(Intent.ACTION_VIEW, Uri.parse(forecast.providerUrl))
                // Sends no link, but is an app itself
                forecast.provider == "Breezy Weather" ->
                    context.packageManager.getLaunchIntentForPackage("org.breezyweather")
                else -> null
            }
            intent?.let { { c: Context -> c.open(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }

        BriefTarget.Alarm -> ::openClock
    }

    private fun openClock(context: Context) {
        context.open(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens the calendar on today. */
    private fun openCalendar(context: Context) {
        val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            .also { ContentUris.appendId(it, System.currentTimeMillis()) }.build()
        context.open(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private companion object {
        val WET_ICONS = setOf(
            Forecast.LIGHT_RAIN, Forecast.RAIN, Forecast.HEAVY_RAIN, Forecast.SLEET, Forecast.SNOW,
            Forecast.HAIL, Forecast.THUNDER, Forecast.THUNDERSTORM,
        )
    }
}
