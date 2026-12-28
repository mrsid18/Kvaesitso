package de.mm20.launcher2.ui.launcher.minimal

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.music.MusicService
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.ui.launcher.pages.HomeApps
import de.mm20.launcher2.ui.launcher.pages.LaunchUsage
import de.mm20.launcher2.ui.launcher.pages.keyOfPackage
import de.mm20.launcher2.ui.launcher.pages.likelihood
import de.mm20.launcher2.ui.launcher.today.DayPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.delay
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.milliseconds

/** What the media row shows. */
@Immutable
data class NowPlaying(val title: String, val artist: String?, val playing: Boolean, val canSkip: Boolean)

/** An app on home. [weight] says how likely it is right now; its position never changes. */
@Immutable
data class MinimalApp(val app: Application, val label: String, val weight: FontWeight)

@OptIn(ExperimentalCoroutinesApi::class)
class MinimalHomeVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val musicService: MusicService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val uiSettings: UiSettings by inject()

    val showWeather: StateFlow<Boolean> = uiSettings.homeScreenMinimalWeather
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** The minute home shows. Each new one also counts the launches again. */
    private val time = MutableStateFlow<ZonedDateTime?>(null)

    // ---- Apps ----

    /** Device defaults in display order. Unresolved ones and the system chooser are skipped. */
    private val defaultPackages: List<String> by lazy {
        val pm = context.packageManager
        fun resolve(intent: Intent, flags: Int = PackageManager.MATCH_DEFAULT_ONLY) =
            pm.resolveActivity(intent, flags)?.activityInfo?.packageName

        fun main(category: String) = resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category), 0)
        listOf(
            homeApps.phonePackage,
            Telephony.Sms.getDefaultSmsPackage(context),
            resolve(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))),
            main(Intent.CATEGORY_APP_CALENDAR),
            main(Intent.CATEGORY_APP_MUSIC),
            resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://"))),
        ).filterNotNull().filter { it != "android" }.distinct()
    }

    /** Pinned apps, then suggestions from usage and the phone app, then the other device defaults. */
    private val homeApps = HomeApps(
        scope = viewModelScope,
        slotsName = "minimal_slots",
        size = SLOTS,
        defaults = { apps, _ -> defaultPackages.mapNotNull(apps::keyOfPackage) },
    )

    /** Up to six apps in a fixed order. Null until loaded. */
    val apps: StateFlow<List<MinimalApp>?> = combine(
        homeApps.ordered.flatMapLatest { list ->
            searchableRepository.getWeights(list.map { it.key }).map { list to it }
        },
        time.filterNotNull(),
    ) { (list, usage), time ->
        val part = DayPart.at(time.toLocalTime())
        val scores = likelihood(
            weights = list.map { usage[it.key] ?: 0.0 },
            counts = list.map { LaunchUsage.count(context, it.key, part) },
        )
        val weights = MutableList(list.size) { if (scores.all { it == 0.0 }) FontWeight.W400 else FontWeight.W300 }
        list.indices.filter { scores[it] > 0.0 }.sortedByDescending { scores[it] }
            .forEachIndexed { rank, i -> weights[i] = RANK_WEIGHTS[rank] }
        list.mapIndexed { i, app -> MinimalApp(app, homeApps.label(app), weights[i]) }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * Notification badges by app key, following Kvaesitso's badge setting. Apart from [apps], so that
     * a new notification doesn't interrupt a hold.
     */
    val badges: StateFlow<Map<String, Int>> = homeApps.badges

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

    fun setTime(time: ZonedDateTime) {
        this.time.value = time
    }

    private companion object {
        const val SLOTS = 6

        /** How long paused media stays on home. */
        const val PAUSED_MEDIA_MS = 60_000L
        val RANK_WEIGHTS = listOf(
            FontWeight.W800, FontWeight.W700, FontWeight.W500,
            FontWeight.W400, FontWeight.W400, FontWeight.W300,
        )
    }
}
