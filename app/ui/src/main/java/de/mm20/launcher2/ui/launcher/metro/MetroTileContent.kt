package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.notifications.NotificationRepository
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.locals.LocalMeasurementSystem
import de.mm20.launcher2.ui.utils.formatTemperature
import java.text.NumberFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Immutable
internal data class MetroTileContent(
    val face: MetroFace? = null,
    val details: MetroDetails? = null,
    val permission: PermissionGroup? = null,
    val day: MetroDayStrip? = null,
)

@Immutable
internal sealed interface MetroDetails {
    data class Inbox(val count: Int, val rows: List<MetroInboxRow>, val repository: NotificationRepository) : MetroDetails
    data class Agenda(val rows: List<MetroAgendaRow>) : MetroDetails
    data class Weather(val hours: List<MetroHour>) : MetroDetails
    data class Player(val music: MetroMusic) : MetroDetails
}

internal data class MetroInboxRow(val notification: Notification, val preview: MetroNotificationPreview)
internal data class MetroAgendaRow(val entry: MetroCalendarEntry, val title: String, val supporting: String?)
internal data class MetroHour(val temperature: String, val time: String, val spokenTime: String, val height: Float)

@Composable
internal fun metroTileContent(
    tile: SheetTile,
    live: MetroLive,
    providers: MetroProviders,
    notifications: MetroNotificationState,
    appNotifications: List<Notification>,
    music: MetroMusic,
): MetroTileContent {
    val app = tile.app
    val personal = app != null && !app.work && !app.privateSpace && !app.app.isPrivate
    val pkg = app?.app?.componentName?.packageName
    val small = tile.config.size == MetroTileSize.Small
    val weather = tile.config.kind == MetroTileKind.Weather || personal && pkg in providers.weatherPackages
    val calendar = personal && pkg in providers.calendarPackages
    val tasks = personal && pkg in providers.taskPackages
    val player = personal && pkg == music.packageName
    val permission = when {
        tile.config.kind == MetroTileKind.Person && !live.contactsAllowed -> PermissionGroup.Contacts
        weather && live.weatherNeedsLocation && !live.weatherLocationAllowed -> PermissionGroup.Location
        tasks && !providers.tasksAllowed && pkg in providers.androidTasksPackages -> PermissionGroup.Tasks
        calendar && !providers.calendarAllowed && pkg in providers.androidCalendarPackages -> PermissionGroup.Calendar
        !notifications.connected && app != null && (!small || personal &&
                (pkg in providers.messagingPackages || pkg in music.playerPackages)) -> PermissionGroup.Notifications
        else -> null
    }
    if (small) return MetroTileContent(permission = permission)

    val locale = LocalConfiguration.current.locales[0]
    val zone = providers.zone
    val today = remember(providers.now, zone) { Instant.ofEpochMilli(providers.now).atZone(zone).toLocalDate() }
    val timeFormat = remember(providers.timePattern, providers.twelveHour, locale, zone) {
        metroTimeFormatter(zone, locale, providers.twelveHour, providers.timePattern)
    }
    fun time(millis: Long): String = timeFormat.format(Instant.ofEpochMilli(millis))
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val count = remember(locale) { NumberFormat.getIntegerInstance(locale) }

    if (weather) {
        val context = LocalContext.current
        val measurement = LocalMeasurementSystem.current
        val high = stringResource(R.string.metro_weather_high)
        fun temperature(value: Double) = formatTemperature(context, value.toFloat(), measurement)
        val face = metroWeatherFace(live.weather?.temperature, live.weatherHigh, ::temperature) { String.format(locale, high, it) }
            ?.copy(second = live.weather?.condition?.takeIf(String::isNotBlank))
        val hours = live.weatherHours
        val heights = remember(hours) { metroHourBarFractions(hours.map { it.temperature }) }
        if (face != null || hours.isNotEmpty()) {
            val hourFormat = remember(locale, zone, providers.twelveHour) {
                metroTimeFormatter(zone, locale, providers.twelveHour, if (providers.twelveHour) "ha" else "H")
            }
            return MetroTileContent(face, MetroDetails.Weather(hours.mapIndexed { index, hour ->
                val instant = Instant.ofEpochMilli(hour.timestamp)
                val exactTime = time(hour.timestamp)
                MetroHour(temperature(hour.temperature),
                    if (instant.atZone(zone).minute == 0) hourFormat.format(instant) else exactTime, exactTime, heights[index])
            }), permission)
        }
    }

    if (tasks) {
        val untitled = stringResource(R.string.metro_untitled_task)
        val entries = remember(providers.events, pkg) {
            providers.events.filter { it.isTask && it.packageName == pkg }.associateBy { it.key }
        }
        val ordered = remember(entries, zone, untitled) { metroTasks(entries.values.map { entry ->
            MetroDueTask(entry.key, entry.title.ifBlank { untitled }, entry.dueTime?.let {
                Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
            }, entry.isCompleted, entry.dueTime)
        }) }
        if (ordered.isNotEmpty()) return MetroTileContent(metroTasksFace(ordered, today) { count.format(it) },
            MetroDetails.Agenda(ordered.take(3).map { MetroAgendaRow(entries.getValue(it.key), it.title, it.due?.format(dateFormat)) }), permission)
    }

    if (calendar) {
        val untitled = stringResource(R.string.metro_untitled_event)
        val isAndroidCalendar = pkg in providers.androidCalendarPackages
        val entries = remember(providers.events, pkg, isAndroidCalendar) {
            providers.events.filter { !it.isTask && (it.packageName == pkg || it.packageName == null && isAndroidCalendar) }
                .associateBy { it.key }
        }
        val events = remember(entries, untitled) { entries.values.mapNotNull { event ->
            event.startTime?.let { MetroAppointment(event.key, event.title.ifBlank { untitled }, it, event.endTime, event.allDay,
                utcAllDay = event.packageName == null) }
        } }
        val upcoming = remember(events, providers.now, zone) { metroUpcoming(events, providers.now, zone) }
        if (upcoming.isNotEmpty()) {
            val allDay = stringResource(R.string.metro_all_day)
            val rows = upcoming.take(3).map { event ->
                val date = event.startDate(zone)
                val timing = if (event.allDay) allDay else stringResource(R.string.metro_event_time_range, time(event.start), time(event.end))
                MetroAgendaRow(entries.getValue(event.key), event.title,
                    if (date == today) timing else stringResource(R.string.metro_tile_details, date.format(dateFormat), timing))
            }
            val strip = if (tile.config.size == MetroTileSize.Wide) remember(events, today, zone) { metroDayStrip(events, today, zone) } else null
            val next = stringResource(R.string.metro_event_at)
            return MetroTileContent(metroCalendarFace(upcoming, { title, at -> String.format(locale, next, title, at) }, ::time),
                MetroDetails.Agenda(rows), permission, strip)
        }
    }

    if (player) {
        val playback = when (music.state) {
            PlaybackState.Playing -> stringResource(R.string.metro_playing)
            PlaybackState.Paused -> stringResource(R.string.metro_paused)
            PlaybackState.Stopped -> null
        }
        val face = metroMusicFace(music.title, music.artist, music.art != null, playback)
        if (face != null) return MetroTileContent(face, MetroDetails.Player(music), permission)
    }

    val privateApp = app?.let { it.work || it.privateSpace || it.app.isPrivate } == true
    val inbox = remember(appNotifications, privateApp) { metroInbox(appNotifications.map {
        val redacted = it.isRedacted || privateApp
        MetroNotificationPreview(it.key, it.postTime, if (redacted) null else it.title, if (redacted) null else it.text,
            redacted, it.canShowBadge, it.isGroupSummary, it.isOngoing, it.isMedia, it.conversationKey)
    }) }
    if (inbox != null) {
        val latest = inbox.latest.mapNotNull { preview -> appNotifications.firstOrNull { it.key == preview.key }?.let { MetroInboxRow(it, preview) } }
        return MetroTileContent(inbox.face { count.format(it) }, MetroDetails.Inbox(inbox.count, latest, notifications.repository), permission)
    }
    return MetroTileContent(permission = permission)
}
