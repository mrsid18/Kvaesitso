package de.mm20.launcher2.ui.launcher.minimal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.icu.util.LocaleData
import android.icu.util.ULocale
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Telephony
import android.text.format.DateFormat
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.music.MusicService
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.MeasurementSystem
import de.mm20.launcher2.preferences.ui.LocaleSettings
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.weather.Forecast
import de.mm20.launcher2.weather.WeatherRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.milliseconds

/** A run of text in the home sentence. Parts with [onTap] are drawn bold and open something. */
@Immutable
data class BriefPart(val text: String, val onTap: ((Context) -> Unit)? = null, val icon: BriefIcon? = null)

/** What the media row shows. */
@Immutable
data class NowPlaying(val title: String, val artist: String?, val playing: Boolean, val canSkip: Boolean)

/** An app on home. [weight] says how likely it is right now; its position never changes. */
@Immutable
data class MinimalApp(val app: Application, val label: String, val weight: FontWeight)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MinimalHomeVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val appRepository: AppRepository by inject()
    private val favoritesService: FavoritesService by inject()
    private val appShortcutRepository: AppShortcutRepository by inject()
    private val calendarRepository: CalendarRepository by inject()
    private val badgeService: BadgeService by inject()
    private val weatherRepository: WeatherRepository by inject()
    private val musicService: MusicService by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val localeSettings: LocaleSettings by inject()

    /** Every call counts, even with an equal time: usage may have changed. */
    private val timeRequests = MutableSharedFlow<ZonedDateTime>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val time: Flow<ZonedDateTime> = timeRequests.debounce(50.milliseconds)

    // ---- Apps ----

    private fun favorites(level: PinnedLevel, limit: Int) = favoritesService.getFavorites(
        includeTypes = listOf(APP_DOMAIN),
        minPinnedLevel = level,
        maxPinnedLevel = level,
        limit = limit,
    ).map { it.filterIsInstance<Application>() }

    /**
     * Pinned apps, then suggestions from usage and the phone app, then the other device defaults.
     * Suggestions only change three times a day, so that apps don't move around under the user's thumb.
     */
    private val orderedApps: Flow<List<Application>> = combine(
        favorites(PinnedLevel.ManuallySorted, SLOTS),
        favorites(PinnedLevel.AutomaticallySorted, SLOTS),
        favorites(PinnedLevel.FrequentlyUsed, SLOTS * 4),
        appRepository.findMany().filter { it.isNotEmpty() },
        searchableRepository.getKeys(
            includeTypes = listOf(APP_DOMAIN),
            maxVisibility = VisibilityLevel.Hidden,
        ).map { it.toSet() }.distinctUntilChanged(),
    ) { manual, automatic, frequent, installed, hidden ->
        val user = Process.myUserHandle()
        val apps = installed.filter { it.user == user && !it.isPrivate && it.key !in hidden }.associateBy { it.key }
        fun keyOf(pkg: String) = apps.values.firstOrNull { it.componentName.packageName == pkg }?.key
        val period = refreshPeriod(LocalDateTime.now())
        val refresh = slots.getString("period", null) != period
        val previous = slots.getString("keys", null)?.takeIf { it.isNotEmpty() }?.split('\n').orEmpty()
        // Sorted by label, because Kvaesitso's own order changes with usage
        val pinned = (manual + automatic.sortedBy { (it.labelOverride ?: it.label).lowercase() }).map { it.key }
        val skip = canSkipSuggestions(previous, pinned, apps.keys, SLOTS, refresh)
        val phone = if (skip) null else phonePackage?.let(::keyOf)
        val suggested = if (skip) emptyList() else {
            val ranked = frequent.map { it.key }.filter { it in apps }
            suggestApps(
                ranked = ranked,
                weights = searchableRepository.getWeights(ranked).first(),
                launches = searchableRepository.getLaunchCounts(ranked).first(),
                phone = phone,
            )
        }
        val keys = arrangeSlots(
            previous = previous,
            pinned = pinned,
            suggested = suggested,
            defaults = if (skip) emptyList() else defaultPackages.mapNotNull(::keyOf),
            eligible = apps.keys,
            size = SLOTS,
            refresh = refresh,
        )
        // Let the first suggestions after a restore appear without waiting for a refresh.
        val savePeriod = refresh && suggested.any { it != phone }
        if (keys != previous || savePeriod) slots.edit {
            if (keys != previous) putString("keys", keys.joinToString("\n"))
            if (savePeriod) putString("period", period)
        }
        keys.mapNotNull { apps[it] }
    }.flowOn(Dispatchers.Default).distinctUntilChanged().shareHomeOrdering(viewModelScope)

    private val slots by lazy { context.getSharedPreferences("minimal_slots", Context.MODE_PRIVATE) }

    private val phonePackage: String? by lazy {
        context.packageManager.resolveActivity(Intent(Intent.ACTION_DIAL), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    /** Device defaults in display order. Unresolved ones and the system chooser are skipped. */
    private val defaultPackages: List<String> by lazy {
        val pm = context.packageManager
        fun resolve(intent: Intent, flags: Int = PackageManager.MATCH_DEFAULT_ONLY) =
            pm.resolveActivity(intent, flags)?.activityInfo?.packageName

        fun main(category: String) = resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category), 0)
        listOf(
            phonePackage,
            Telephony.Sms.getDefaultSmsPackage(context),
            resolve(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))),
            main(Intent.CATEGORY_APP_CALENDAR),
            main(Intent.CATEGORY_APP_MUSIC),
            resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://"))),
        ).filterNotNull().filter { it != "android" }.distinct()
    }

    /** Up to six apps in a fixed order. Null until loaded. */
    val apps: StateFlow<List<MinimalApp>?> = combine(
        orderedApps.flatMapLatest { list ->
            searchableRepository.getWeights(list.map { it.key }).map { list to it }
        },
        time,
    ) { (list, usage), time ->
        val part = DayPart.at(time.toLocalTime())
        val scores = likelihood(
            weights = list.map { usage[it.key] ?: 0.0 },
            counts = list.map { MinimalUsage.count(context, it.key, part) },
        )
        val weights = MutableList(list.size) { if (scores.all { it == 0.0 }) FontWeight.W400 else FontWeight.W300 }
        list.indices.filter { scores[it] > 0.0 }.sortedByDescending { scores[it] }
            .forEachIndexed { rank, i -> weights[i] = RANK_WEIGHTS[rank] }
        list.mapIndexed { i, app -> MinimalApp(app, app.labelOverride ?: app.label, weights[i]) }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * Notification badges by app key, following Kvaesitso's badge setting. Apart from [apps], so that
     * a new notification doesn't interrupt a hold.
     */
    val badges: StateFlow<Map<String, Int>> = orderedApps.flatMapLatest { list ->
        if (list.isEmpty()) flowOf(emptyMap())
        else combine(list.map { app -> badgeService.getBadge(app).map { app.key to it?.number } }) { all ->
            buildMap { for ((key, number) in all) if (number != null) put(key, number) }
        }
    }.safe(emptyMap()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // ---- Media ----

    /** Title and elapsed time of the latest pause. Outlives the flow, which restarts on returning home. */
    private var pausedAt: Pair<String, Long>? = null

    /** Null when nothing is playing or was just paused, or without notification access. */
    val nowPlaying: StateFlow<NowPlaying?> = combine(
        musicService.playbackState,
        musicService.title,
        musicService.artist,
        musicService.supportedActions,
    ) { state, title, artist, actions ->
        if (title.isNullOrBlank() || state == PlaybackState.Stopped) null
        else NowPlaying(
            title = title,
            artist = artist?.takeIf { it.isNotBlank() && it != title },
            playing = state == PlaybackState.Playing,
            canSkip = actions.skipToNext,
        )
    }.safe<NowPlaying?>(null).distinctUntilChanged().transformLatest {
        // Players report "stopped" for a moment while they load the next track
        if (it == null) delay(1500.milliseconds)
        if (it == null || it.playing) {
            if (it != null) pausedAt = null
            emit(it)
            return@transformLatest
        }
        // Paused: stays a while to be resumed, then gives its place back
        val now = SystemClock.elapsedRealtime()
        val since = pausedAt?.takeIf { (title) -> title == it.title }?.second ?: now
        pausedAt = it.title to since
        val left = PAUSED_MEDIA_MS - (now - since)
        if (left > 0) {
            emit(it)
            delay(left.milliseconds)
        }
        emit(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** How far the current track is, 0 to 1. Null if it doesn't say. */
    val progress: StateFlow<Float?> = combine(musicService.position, musicService.duration) { position, duration ->
        if (position == null || duration == null) null else (position.toFloat() / duration).coerceIn(0f, 1f)
    }.safe<Float?>(null).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun togglePause() = musicService.togglePause()
    fun skipToNext() = musicService.next()
    fun openPlayer(context: Context) {
        musicService.openPlayer()?.let { send(it, context) }
    }

    // ---- Brief ----

    private fun <T> Flow<T>.safe(default: T): Flow<T> = catch { emit(default) }.onStart { emit(default) }

    private val events = time.map { it.toLocalDate() }.distinctUntilChanged().flatMapLatest { day ->
        val zone = ZoneId.systemDefault()
        calendarRepository.findMany(
            from = day.atStartOfDay(zone).toInstant().toEpochMilli(),
            to = day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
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

    /** The sentence for the time last passed to [setTime]. Empty until the first data arrives. */
    val brief: StateFlow<List<BriefPart>> = combine(sources, time) { s, t ->
        // Resolved per sentence, so that a language change applies without a restart
        val strings = ResourceBriefStrings(localizedContext())
        buildBrief(inputOf(s, t), strings).map { BriefPart(it.text, actionOf(it.target, s), it.icon) }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    fun openClock(context: Context) {
        context.open(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens the calendar on today. */
    fun openCalendar(context: Context) {
        val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            .also { ContentUris.appendId(it, System.currentTimeMillis()) }.build()
        context.open(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun send(intent: PendingIntent, context: Context) {
        try {
            intent.sendWithBackgroundPermission(context)
        } catch (e: PendingIntent.CanceledException) {
            // The app withdrew it; nothing to open.
        }
    }

    /** Shows the sentence and weights as of [time]: the current time, or one the user looks ahead to. */
    fun setTime(time: ZonedDateTime) {
        timeRequests.tryEmit(time)
    }

    /** At most [limit] shortcuts for [app]; empty if this isn't the default launcher. */
    suspend fun shortcuts(app: MinimalApp, limit: Int = 4): List<AppShortcut> = try {
        withTimeoutOrNull(1000) {
            appShortcutRepository.findMany(
                componentName = app.app.componentName,
                user = app.app.user,
                manifest = true,
                dynamic = true,
                limit = limit,
            ).first().toList()
        } ?: emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    private companion object {
        const val SLOTS = 6

        /** How long paused media stays on home. */
        const val PAUSED_MEDIA_MS = 60_000L

        /** LauncherApp.Domain, which is internal to :data:applications. */
        const val APP_DOMAIN = "app"
        val RANK_WEIGHTS = listOf(
            FontWeight.W800, FontWeight.W700, FontWeight.W500,
            FontWeight.W400, FontWeight.W400, FontWeight.W300,
        )
        val WET_ICONS = setOf(
            Forecast.LIGHT_RAIN, Forecast.RAIN, Forecast.HEAVY_RAIN, Forecast.SLEET, Forecast.SNOW,
            Forecast.HAIL, Forecast.THUNDER, Forecast.THUNDERSTORM,
        )
    }
}
