package de.mm20.launcher2.ui.launcher.metro

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.notifications.NotificationRepository
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.delay
import org.koin.compose.currentKoinScope
import java.text.NumberFormat

private val RunningSurface = Color(0xFFF4F8FB)
private val RunningInk = Color(0xFF0B1726)

private data class MetroRunningClock(val wall: Long, val elapsed: Long)
private fun readMetroRunningClock() = MetroRunningClock(System.currentTimeMillis(), SystemClock.elapsedRealtime())

@Composable
internal fun BoxScope.MetroRunningBar(
    modifier: Modifier = Modifier,
    visible: Boolean,
    enabled: Boolean,
    panel: Boolean,
    onPanelChange: (Boolean) -> Unit,
    notifications: List<Notification>,
    media: MetroMusic,
    onFind: () -> Unit,
    onEdit: () -> Unit,
    editEnabled: Boolean,
    onOpenApp: (Notification) -> Unit,
) {
    val owner = LocalLifecycleOwner.current
    val playing = media.state == PlaybackState.Playing && media.packageName != null
    val eligible = remember(notifications, playing) {
        selectMetroRunningItems(notifications.map {
            MetroRunningNotification(it.key, it.postTime, it.isOngoing, it.isGroupSummary, it.isMedia,
                it.isRedacted, it.progress, it.progressMax, it.progressIndeterminate,
                it.whenMillis.takeIf { _ -> it.showsChronometer }, it.chronometerCountsDown)
        }, playing)
    }
    val posted = remember(notifications) { notifications.associateBy { it.key } }
    val position = media.position
    val duration = media.duration?.takeIf { it > 0L }
    val clock = remember(eligible, visible, position) { mutableStateOf(readMetroRunningClock()) }
    val active by remember(eligible, clock, position, duration) {
        derivedStateOf(structuralEqualityPolicy()) {
            val now = clock.value
            val mediaFinished = duration != null && position?.at(now.elapsed)?.let { it >= duration } == true
            visibleMetroRunningItems(eligible, now.wall, mediaFinished)
        }
    }
    val ticking = active.any { it is MetroRunningItem.Notification && it.chronometer != null } ||
        MetroRunningItem.Media in active && position != null && position.updatedAt > 0 && position.speed.isFinite() && position.speed != 0f
    LaunchedEffect(visible, ticking, clock, owner) {
        if (!visible || !ticking) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                clock.value = readMetroRunningClock()
                delay(1000L - clock.value.elapsed % 1000L)
            }
        }
    }

    val lead = active.firstOrNull()
    LaunchedEffect(panel, visible, lead == null) {
        if (panel && (!visible || lead == null)) onPanelChange(false)
    }
    val find = stringResource(R.string.metro_find_app)
    val edit = stringResource(R.string.metro_edit)
    Box(modifier.matchParentSize()) {
        if (lead == null) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                MetroBar(find, edit, enabled, editEnabled, onFind, onEdit)
            }
            return@Box
        }

        if (panel && visible) {
            val koin = currentKoinScope()
            val repository = remember(koin) { koin.get<NotificationRepository>() }
            val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
            val name = stringResource(R.string.metro_running_panel)
            LazyColumn(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp).fillMaxWidth()
                    .clip(shape).background(RunningSurface).metroPanelHitArea().semantics { paneTitle = name },
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp),
            ) {
                items(active, key = { if (it is MetroRunningItem.Notification) "notification:${it.key}" else "media" }) { item ->
                    MetroRunningRow(item, posted.notificationFor(item), media, clock, enabled, repository,
                        onOpened = { onPanelChange(false) }, onOpenApp = onOpenApp)
                }
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp),
            horizontalArrangement = Arrangement.spacedBy(MetroGap),
        ) {
            val left = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 6.dp, bottomEnd = 6.dp)
            val center = RoundedCornerShape(6.dp)
            val right = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 28.dp, bottomEnd = 28.dp)
            Box(
                Modifier.size(64.dp, 56.dp).metroPress(find, left, enabled = enabled, onClick = onFind)
                    .clip(left).background(MetroControl),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.search_24px), null, Modifier.size(22.dp), tint = Color.White) }

            val toggle = stringResource(if (panel) R.string.metro_hide_running else R.string.metro_show_running)
            Row(
                Modifier.weight(1f).height(56.dp)
                    .metroPress(toggle, center, RunningInk, enabled = enabled) { onPanelChange(!panel) }
                    .clip(center).background(RunningSurface)
                    .drawBehind {
                        val fraction = lead.fractionAt(media, clock) ?: return@drawBehind
                        val height = 4.dp.toPx()
                        drawRect(RunningInk, topLeft = Offset(0f, size.height - height),
                            size = Size(size.width * fraction, height))
                    }.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val title = metroRunningTitle(lead, posted.notificationFor(lead), media)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MetroText(title, 18, RunningInk, Modifier.weight(1f, fill = false))
                    MetroRunningValue(lead, media, clock)
                }
                if (active.size > 1) MetroText(stringResource(R.string.metro_running_more, active.size - 1), 16, RunningInk)
            }

            Box(
                Modifier.width(88.dp).height(56.dp).metroPress(edit, right, enabled = enabled && editEnabled, onClick = onEdit)
                    .clip(right).background(MetroControl),
                contentAlignment = Alignment.Center,
            ) { MetroText(edit, 18) }
        }
    }
}

private fun Map<String, Notification>.notificationFor(item: MetroRunningItem): Notification? =
    (item as? MetroRunningItem.Notification)?.key?.let(::get)

@Composable
private fun metroRunningTitle(item: MetroRunningItem, notification: Notification?, media: MetroMusic): String = when (item) {
    is MetroRunningItem.Notification -> notification?.title ?: stringResource(R.string.metro_running_notification)
    MetroRunningItem.Media -> media.title ?: stringResource(R.string.metro_playing)
}

@Composable
private fun MetroRunningValue(item: MetroRunningItem, media: MetroMusic, clock: State<MetroRunningClock>, title: String? = null) {
    val locale = LocalConfiguration.current.locales[0]
    val value = when (item) {
        is MetroRunningItem.Notification -> item.chronometer?.let {
            formatMetroRunningTime(it.millisAt(clock.value.wall), locale, roundUp = it.countsDown)
        } ?: item.fraction?.let {
            // Only completed items should ever reach 100%.
            NumberFormat.getPercentInstance(locale).format((it * 100).toInt().coerceAtMost(99) / 100.0)
        }
        MetroRunningItem.Media -> media.position?.let {
            val position = it.at(clock.value.elapsed)
            formatMetroRunningTime(media.duration?.let(position::coerceAtMost) ?: position, locale)
        }
    }
    val text = when {
        title != null && value != null -> stringResource(R.string.metro_running_item_value, title, value)
        else -> title ?: value
    }
    if (text != null) ProvideTextStyle(TextStyle(fontFeatureSettings = "tnum")) {
        MetroText(text, 18, RunningInk, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun MetroRunningRow(
    item: MetroRunningItem,
    notification: Notification?,
    media: MetroMusic,
    clock: State<MetroRunningClock>,
    enabled: Boolean,
    repository: NotificationRepository,
    onOpened: () -> Unit,
    onOpenApp: (Notification) -> Unit,
) {
    val context = LocalContext.current
    val title = metroRunningTitle(item, notification, media)
    val info = when (item) {
        is MetroRunningItem.Notification -> notification?.text?.takeUnless { it == title }
            ?: if (item.indeterminate) stringResource(R.string.metro_running_ongoing) else null
        MetroRunningItem.Media -> media.artist ?: stringResource(R.string.metro_playing).takeUnless { title == it }
    }
    val action = notification?.liveAction
    val canPause = item == MetroRunningItem.Media && media.actions.pause
    val label = action?.title ?: stringResource(if (canPause) R.string.metro_pause else R.string.metro_open)
    var failed by remember(item) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                MetroRunningValue(item, media, clock, title)
                if (info != null) MetroText(info, 16, RunningInk, lines = 2)
            }
            val shape = RoundedCornerShape(22.dp)
            Box(Modifier.widthIn(min = 88.dp, max = 132.dp).heightIn(min = 44.dp)
                .metroPress(label, shape, RunningInk, enabled = enabled && (notification != null || item == MetroRunningItem.Media)) {
                    if (notification != null) {
                        when {
                            action != null -> failed = !repository.performLiveAction(context, notification, action)
                            notification.contentIntent != null -> {
                                failed = !repository.openNotification(context, notification)
                                if (!failed) onOpened()
                            }
                            else -> {
                                onOpened()
                                onOpenApp(notification)
                            }
                        }
                    } else if (canPause) {
                        media.pause()
                    } else if (item == MetroRunningItem.Media) {
                        failed = !media.open(context)
                        if (!failed) onOpened()
                    }
                }.clip(shape).background(RunningInk).padding(horizontal = 14.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) { MetroText(label, 16, weight = FontWeight.SemiBold, lines = 2) }
        }
        if (failed) MetroText(stringResource(R.string.metro_running_action_failed), 14, RunningInk,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        val showTrack = when (item) {
            is MetroRunningItem.Notification -> item.fraction != null || item.indeterminate
            MetroRunningItem.Media -> media.position != null && (media.duration ?: 0L) > 0L
        }
        if (showTrack) Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp)
            .clip(RoundedCornerShape(3.dp)).background(RunningInk.copy(alpha = 0.15f))
            .drawBehind {
                item.fractionAt(media, clock)?.let { drawRect(RunningInk, size = Size(size.width * it, size.height)) }
            })
    }
}

private fun MetroRunningItem.fractionAt(media: MetroMusic, clock: State<MetroRunningClock>): Float? = when (this) {
    is MetroRunningItem.Notification -> fraction
    MetroRunningItem.Media -> {
        val duration = media.duration?.takeIf { it > 0L }
        val position = media.position?.at(clock.value.elapsed)
        if (duration != null && position != null) (position.toDouble() / duration).coerceIn(0.0, 1.0).toFloat() else null
    }
}
