package de.mm20.launcher2.ui.launcher.metro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.ContactsContract.Contacts
import android.text.format.DateFormat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalContext
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.preferences.TimeFormat
import de.mm20.launcher2.preferences.ui.LocaleSettings
import de.mm20.launcher2.preferences.weather.WeatherSettings
import de.mm20.launcher2.weather.Forecast
import de.mm20.launcher2.weather.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.currentKoinScope
import org.koin.core.scope.Scope
import java.time.ZoneId

@Immutable
internal data class MetroLive(
    val weather: Forecast? = null,
    val weatherHigh: Double? = null,
    val weatherHours: List<Forecast> = emptyList(),
    val weatherLocationAllowed: Boolean = false,
    val weatherNeedsLocation: Boolean = false,
    val alarm: MetroAlarm? = null,
    val battery: MetroBattery? = null,
    val freeBytes: Long? = null,
    val canPickPerson: Boolean = false,
    val contactsAllowed: Boolean = false,
    val people: Map<String, MetroPerson> = emptyMap(),
)

@Immutable
internal data class MetroAlarm(val timestamp: Long, val show: PendingIntent?, val zone: ZoneId, val twelveHour: Boolean)

internal data class MetroBattery(val level: Int, val scale: Int, val status: Int)

@Immutable
internal data class MetroPerson(val name: String, val photo: Bitmap?, val uri: Uri)

internal fun metroSpecialTile(kind: MetroTileKind, key: String? = null) = MetroTileConfig(
    id = when (kind) {
        MetroTileKind.Weather -> "weather"
        MetroTileKind.Person -> "person:$key"
        else -> "metro:${kind.name}"
    }, key = key, kind = kind, size = MetroTileSize.Medium,
)

@Composable
internal fun metroLiveTiles(
    visible: Boolean,
    picker: Boolean,
    configs: List<MetroTileConfig>,
    weatherAppPinned: Boolean = false,
): MetroLive {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val koin = currentKoinScope()
    val kinds = configs.mapTo(mutableSetOf()) { it.kind }
    val contacts = configs.filter { it.kind == MetroTileKind.Person }.mapNotNull { it.key }.toSet()
    return produceState(MetroLive(), context, owner, visible, picker, kinds, contacts, weatherAppPinned) {
        if (!visible) return@produceState
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (picker || weatherAppPinned || MetroTileKind.Weather in kinds) launch {
                metroWeather(context, koin).flowOn(Dispatchers.IO).collect { (allowed, needsLocation, forecasts) ->
                    value = value.copy(weather = forecasts.current, weatherHigh = forecasts.high,
                        weatherHours = forecasts.hours, weatherLocationAllowed = allowed, weatherNeedsLocation = needsLocation)
                }
            }
            if (picker || MetroTileKind.NextAlarm in kinds) launch {
                metroAlarms(context, koin).flowOn(Dispatchers.IO).collect { value = value.copy(alarm = it) }
            }
            if (picker || MetroTileKind.Battery in kinds) launch {
                context.metroEvents(Intent.ACTION_BATTERY_CHANGED).map { intent ->
                    intent?.let {
                        val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        if (scale > 0 && level in 0..scale) MetroBattery(level, scale,
                            it.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)) else null
                    }
                }.distinctUntilChanged().flowOn(Dispatchers.IO).collect { value = value.copy(battery = it) }
            }
            if (picker || MetroTileKind.Storage in kinds) launch {
                metroStorage(context).flowOn(Dispatchers.IO).collect { value = value.copy(freeBytes = it) }
            }
            if (picker || contacts.isNotEmpty()) launch {
                val canPick = withContext(Dispatchers.IO) {
                    ActivityResultContracts.PickContact().createIntent(context, null).resolveActivity(context.packageManager) != null
                }
                metroContacts(context, koin, contacts).flowOn(Dispatchers.IO).collect { (allowed, people) ->
                    value = value.copy(canPickPerson = canPick, contactsAllowed = allowed, people = people)
                }
            } else if (value.people.isNotEmpty()) {
                value = value.copy(people = emptyMap())
            }
        }
    }.value
}

private fun metroAlarms(context: Context, koin: Scope): Flow<MetroAlarm?> = flow {
    val events = context.metroEvents(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)
    combine(events, koin.get<LocaleSettings>().timeFormat) { _, format ->
        context.getSystemService<AlarmManager>()?.nextAlarmClock?.let {
            val twelveHour = when (format) {
                TimeFormat.System -> !DateFormat.is24HourFormat(context)
                TimeFormat.TwelveHour -> true
                TimeFormat.TwentyFourHour -> false
            }
            MetroAlarm(it.triggerTime, it.showIntent, ZoneId.systemDefault(), twelveHour)
        }
    }.distinctUntilChanged().collect { emit(it) }
}

private fun metroWeather(context: Context, koin: Scope): Flow<Triple<Boolean, Boolean, MetroWeatherWindow>> = flow {
    val repository = koin.get<WeatherRepository>()
    val settings = koin.get<WeatherSettings>()
    val permissions = koin.get<PermissionsManager>()
    combine(repository.getActiveProvider(), settings, permissions.hasPermission(PermissionGroup.Location),
        repository.getForecasts(), context.metroEvents(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED),
    ) { provider, configuration, _, forecasts, _ ->
        val allowed = permissions.checkPermissionOnce(PermissionGroup.Location)
        val active = provider != null && provider.id == configuration.provider
        val needsLocation = active && configuration.autoLocation && !provider.managedLocation
        val ready = active && configuration.lastUpdate > 0L && (!needsLocation || allowed)
        Triple(allowed, needsLocation, if (ready) {
            metroWeatherWindow(forecasts, System.currentTimeMillis(), ZoneId.systemDefault())
        } else MetroWeatherWindow())
    }.distinctUntilChanged().collect { emit(it) }
}

internal fun Context.metroEvents(vararg actions: String): Flow<Intent?> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { trySend(intent) }
    }
    val filter = IntentFilter().apply { actions.forEach(::addAction) }
    val sticky = ContextCompat.registerReceiver(this@metroEvents, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(sticky)
    awaitClose { unregisterReceiver(receiver) }
}.conflate()

@Suppress("DEPRECATION") // These protected broadcasts still report storage thresholds to dynamic receivers.
private fun metroStorage(context: Context): Flow<Long?> =
    context.metroEvents(Intent.ACTION_DEVICE_STORAGE_LOW, Intent.ACTION_DEVICE_STORAGE_OK, Intent.ACTION_TIME_TICK)
        .map {
            try {
                StatFs(Environment.getDataDirectory().path).availableBytes.takeIf { it >= 0 }
            } catch (_: IllegalArgumentException) {
                null
            }
        }.distinctUntilChanged()

@OptIn(ExperimentalCoroutinesApi::class)
private fun metroContacts(context: Context, koin: Scope, keys: Set<String>): Flow<Pair<Boolean, Map<String, MetroPerson>>> =
    flow {
        val permissions = koin.get<PermissionsManager>()
        permissions.hasPermission(PermissionGroup.Contacts).flatMapLatest {
            if (!permissions.checkPermissionOnce(PermissionGroup.Contacts)) flowOf(false to emptyMap())
            else if (keys.isEmpty()) flowOf(true to emptyMap())
            else context.contactChanges().map {
                true to keys.mapNotNull { key -> readMetroPerson(context, key.toUri())?.let { key to it } }.toMap()
            }
        }.collect { emit(it) }
    }

private fun Context.contactChanges(): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) { trySend(Unit) }
    }
    val resolver = contentResolver
    try {
        resolver.registerContentObserver(Contacts.CONTENT_URI, true, observer)
    } catch (_: SecurityException) {
        trySend(Unit)
        close()
        return@callbackFlow
    }
    trySend(Unit)
    awaitClose { resolver.unregisterContentObserver(observer) }
}.conflate()

// Accept only the Android contacts provider; a restored layout is not authority to read arbitrary URIs.
internal fun readMetroPerson(context: Context, uri: Uri): MetroPerson? {
    if (uri.scheme != "content" || uri.authority != Contacts.CONTENT_URI.authority ||
        uri.query != null || !isMetroContactItemPath(uri.pathSegments)) return null
    return try {
        val resolver = context.contentResolver
        resolver.query(uri, arrayOf(Contacts.DISPLAY_NAME_PRIMARY, Contacts.LOOKUP_KEY, Contacts._ID), null, null, null)?.use {
            if (!it.moveToFirst()) return null
            val name = it.getString(0)?.takeIf(String::isNotBlank) ?: return null
            val key = it.getString(1)?.takeIf(String::isNotBlank) ?: return null
            val lookup = Contacts.CONTENT_LOOKUP_URI.buildUpon().appendPath(key).build()
            val photoUri = ContentUris.withAppendedId(Contacts.CONTENT_URI, it.getLong(2))
            val photo = Contacts.openContactPhotoInputStream(resolver, photoUri)?.use { stream -> BitmapFactory.decodeStream(stream) }
            MetroPerson(name, photo, lookup)
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
