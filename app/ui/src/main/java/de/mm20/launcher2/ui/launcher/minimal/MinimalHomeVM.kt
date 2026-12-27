package de.mm20.launcher2.ui.launcher.minimal

import de.mm20.launcher2.ui.launcher.today.DayPart
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.music.MusicService
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.milliseconds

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
    private val badgeService: BadgeService by inject()
    private val musicService: MusicService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()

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

    private fun <T> Flow<T>.safe(default: T): Flow<T> = catch { emit(default) }.onStart { emit(default) }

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

    private fun send(intent: PendingIntent, context: Context) {
        try {
            intent.sendWithBackgroundPermission(context)
        } catch (e: PendingIntent.CanceledException) {
            // The app withdrew it; nothing to open.
        }
    }

    /** Shows the weights as of [time]: the current time, or one the user looks ahead to. */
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
    }
}
