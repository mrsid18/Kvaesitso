package de.mm20.launcher2.ui.launcher.metro

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityOptionsCompat
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.locals.LocalMeasurementSystem
import de.mm20.launcher2.ui.settings.SettingsActivity
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex
import de.mm20.launcher2.ui.utils.formatTemperature
import de.mm20.launcher2.weather.Forecast

internal data class MetroReading(
    val name: String,
    val icon: Int,
    val value: String? = null,
    val supporting: String? = null,
    val person: MetroPerson? = null,
    val compactValue: String? = value,
) {
    @Composable
    fun description(): String = listOfNotNull(name, value, supporting).reduce { label, info ->
        stringResource(R.string.metro_tile_details, label, info)
    }
}

@Composable
internal fun metroReading(config: MetroTileConfig, live: MetroLive): MetroReading {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return when (config.kind) {
        MetroTileKind.Weather -> {
            val weather = live.weather
            MetroReading(stringResource(R.string.metro_weather), when {
                weather?.icon != Forecast.CLEAR -> R.drawable.device_thermostat_24px
                weather.night -> R.drawable.dark_mode_24px
                else -> R.drawable.light_mode_24px
            }, weather?.let { formatTemperature(context, it.temperature.toFloat(), LocalMeasurementSystem.current) },
                if (weather == null) stringResource(R.string.metro_set_up_weather) else weather.condition.takeIf(String::isNotBlank))
        }
        MetroTileKind.NextAlarm -> MetroReading(
            stringResource(R.string.metro_next_alarm), R.drawable.alarm_24px,
            live.alarm?.let { alarm ->
                remember(alarm, locale) {
                    val pattern = DateFormat.getBestDateTimePattern(locale, if (alarm.twelveHour) "hm" else "Hm")
                    metroAlarmTime(alarm.timestamp, alarm.zone, locale, alarm.twelveHour, pattern)
                }
            },
            if (live.alarm == null) stringResource(R.string.metro_no_alarm) else null,
        )
        MetroTileKind.Battery -> {
            val battery = live.battery
            val status = when (battery?.status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> R.string.metro_battery_charging
                BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> R.string.metro_battery_not_charging
                BatteryManager.BATTERY_STATUS_FULL -> R.string.metro_battery_full
                else -> null
            }
            MetroReading(
                stringResource(R.string.metro_battery),
                if (battery?.status == BatteryManager.BATTERY_STATUS_CHARGING) R.drawable.battery_charging_full_24px
                else R.drawable.battery_full_24px,
                remember(battery, locale) { battery?.let { metroBatteryPercent(it.level, it.scale, locale) } },
                status?.let { stringResource(it) },
            )
        }
        MetroTileKind.Storage -> {
            val free = live.freeBytes
            val size = remember(free, locale) { free?.let { metroFreeStorage(it, locale) } }
            val unitLabel = size?.let { (_, unit) ->
                stringResource(when (unit) {
                    MetroStorageUnit.B -> R.string.metro_storage_b
                    MetroStorageUnit.KB -> R.string.metro_storage_kb
                    MetroStorageUnit.MB -> R.string.metro_storage_mb
                    MetroStorageUnit.GB -> R.string.metro_storage_gb
                    MetroStorageUnit.TB -> R.string.metro_storage_tb
                })
            }
            MetroReading(stringResource(R.string.metro_storage), R.drawable.folder_24px,
                size?.first, unitLabel?.let { stringResource(R.string.metro_storage_free, it) },
                compactValue = unitLabel?.let { stringResource(R.string.metro_storage_value, size.first, it) })
        }
        MetroTileKind.Person -> {
            val person = live.people[config.key]
            MetroReading(
                person?.name ?: stringResource(R.string.metro_person), R.drawable.person_24px,
                supporting = if (person != null) null else if (config.key == null) stringResource(R.string.metro_choose_contact)
                else stringResource(R.string.metro_contact_unavailable), person = person,
            )
        }
        else -> error("Not a Metro special tile: ${config.kind}")
    }
}

@Composable
internal fun BoxScope.MetroReadingContent(
    reading: MetroReading,
    ink: Color,
    small: Boolean,
    picker: Boolean = false,
    editingCorners: Boolean = false,
) {
    val person = reading.person
    val text = if (small) reading.compactValue else reading.value
    if (small) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = if (editingCorners) 6.dp else 3.dp),
            horizontalAlignment = if (editingCorners) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (text == null || reading.supporting != null) {
                MetroReadingIcon(reading, ink, if (text == null) 30 else 22)
            }
            if (text != null) {
                MetroNumber(text, ink, 22, Modifier.fillMaxWidth().heightIn(max = 30.dp),
                    if (editingCorners) TextAlign.Start else TextAlign.Center)
            }
        }
        return
    }
    val trailing = if (picker || editingCorners) 50.dp else 14.dp
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = trailing, top = 8.dp, bottom = 12.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = if (text == null) Alignment.CenterStart else Alignment.TopStart) {
            if (text != null) {
                val numberEnd = if (!picker && !editingCorners) 28.dp else 0.dp
                MetroNumber(text, ink, if (picker) 72 else 80, Modifier.fillMaxWidth().padding(end = numberEnd))
            } else {
                MetroReadingIcon(reading, ink, if (person == null) 40 else 58)
            }
        }
        MetroText(reading.name, if (picker) 18 else 16, ink, weight = if (picker) FontWeight.SemiBold else FontWeight.Medium)
        reading.supporting?.let { MetroText(it, if (picker) 15 else 14, ink) }
    }
    if (!picker && !editingCorners && text != null) {
        Icon(painterResource(reading.icon), null, Modifier.align(AbsoluteAlignment.TopRight).padding(12.dp).size(24.dp), tint = ink)
    }
}

@Composable
private fun MetroReadingIcon(reading: MetroReading, ink: Color, size: Int) {
    val person = reading.person
    if (person?.photo != null) {
        Image(remember(person.photo) { person.photo.asImageBitmap() }, null,
            Modifier.size(size.dp).clip(CircleShape), contentScale = ContentScale.Crop)
    } else if (person != null) {
        val locale = LocalConfiguration.current.locales[0]
        val initials = remember(person.name, locale) {
            person.name.split(Regex("\\s+")).filter(String::isNotEmpty).take(2)
                .joinToString("") { it.take(Character.charCount(it.codePointAt(0))).uppercase(locale) }
        }
        MetroText(initials, size * 2 / 3, ink, weight = FontWeight.SemiBold)
    } else {
        Icon(painterResource(reading.icon), null, Modifier.size(size.dp), tint = ink)
    }
}

private val MetroNumeralFont = GoogleSansFlex(mapOf("wdth" to 75f))

@Composable
internal fun MetroNumber(
    value: String,
    ink: Color,
    size: Int,
    modifier: Modifier,
    alignment: TextAlign = TextAlign.Start,
) {
    val scale = if (size >= 72) LocalDensity.current.fontScale.coerceAtLeast(1f) else 1f
    BasicText(value, modifier, style = TextStyle(
        color = ink, fontFamily = MetroNumeralFont, fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum", letterSpacing = (-0.03).em, textAlign = alignment,
    ), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(12.sp, (size / scale).coerceAtLeast(12f).sp, 1.sp))
}

internal fun openMetroSpecial(context: Context, config: MetroTileConfig, live: MetroLive, bounds: IntRect?) {
    val decor = (context as? AppCompatActivity)?.window?.decorView
    val options = if (decor == null || bounds == null) null else ActivityOptionsCompat.makeClipRevealAnimation(
        decor, bounds.left, bounds.top, bounds.width, bounds.height,
    ).toBundle()
    when (config.kind) {
        MetroTileKind.Weather -> context.tryStartActivity(Intent(context, SettingsActivity::class.java).apply {
            putExtra(SettingsActivity.EXTRA_ROUTE, SettingsActivity.ROUTE_WEATHER_INTEGRATION)
        }, options)
        MetroTileKind.NextAlarm -> try {
            val intent = live.alarm?.show
            if (intent != null) intent.sendWithBackgroundPermission(context)
            else context.tryStartActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS), options)
        } catch (_: PendingIntent.CanceledException) {
            context.tryStartActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS), options)
        }
        MetroTileKind.Person -> live.people[config.key]?.let {
            context.tryStartActivity(Intent(Intent.ACTION_VIEW, it.uri), options)
        } ?: Toast.makeText(context, R.string.metro_contact_unavailable, Toast.LENGTH_SHORT).show()
        MetroTileKind.Battery -> context.tryStartActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY), options)
        MetroTileKind.Storage -> context.tryStartActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), options)
        else -> Unit
    }
}
