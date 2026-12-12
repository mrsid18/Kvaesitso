package de.mm20.launcher2.ui.launcher.metro

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
import kotlin.math.roundToInt

private val RunningSurface = Color(0xFFF4F8FB)
private val RunningInk = Color(0xFF0B1726)
private val CompactFindWidth = 64.dp

private fun findWidth(width: Float, compact: Float, progress: Float) =
    width - (width - minOf(width, compact)) * progress.coerceIn(0f, 1f)

private data class MetroFindClip(val width: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val ltr = layoutDirection == LayoutDirection.Ltr
        val start = if (ltr) 0f else size.width - width
        val outer = CornerRadius(minOf(28.dp.toPx(), width / 2f))
        val inner = CornerRadius(minOf(6.dp.toPx(), width / 2f))
        val left = if (ltr) outer else inner
        val right = if (ltr) inner else outer
        Outline.Rounded(RoundRect(Rect(start, 0f, start + width, size.height), left, right, right, left))
    }
}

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
    val moving = MetroRunningItem.Media in active && position != null && position.updatedAt > 0 && position.speed.isFinite() && position.speed != 0f
    val ticking = moving || active.any { it is MetroRunningItem.Notification && it.chronometer != null }
    val elapsed = remember(clock) { mutableLongStateOf(clock.value.elapsed) }
    val motion = metroAnimationScale()
    LaunchedEffect(visible, ticking, moving, clock, owner) {
        if (!visible || !ticking) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                if (now / 1000 != clock.value.elapsed / 1000) clock.value = readMetroRunningClock()
                if (moving && duration != null && metroMotionEnabled(motion())) {
                    // About a pixel per step for a typical song. Redrawing every frame would only cost battery.
                    elapsed.longValue = now
                    delay(250L - now % 250L)
                } else delay(1000L - now % 1000L)
            }
        }
    }

    val lead = active.firstOrNull()
    val (barItem, barProgress) = rememberMetroReveal(lead)
    val (panelItems, panelProgress) = rememberMetroReveal(active.takeIf { visible && panel && it.isNotEmpty() })
    val mediaTime = { if (moving && duration != null && metroMotionEnabled(motion())) elapsed.longValue else clock.value.elapsed }
    LaunchedEffect(panel, visible, lead == null) {
        if (panel && (!visible || lead == null)) onPanelChange(false)
    }
    val find = stringResource(R.string.metro_find_app)
    val edit = stringResource(R.string.metro_edit)
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val findFocus = remember(barProgress) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                val width = findWidth(size.width, with(density) { CompactFindWidth.toPx() }, barProgress.value)
                return MetroFindClip(width).createOutline(size, layoutDirection, density)
            }
        }
    }
    Box(modifier.matchParentSize()) {
        if (panelItems != null && visible) {
            val koin = currentKoinScope()
            val repository = remember(koin) { koin.get<NotificationRepository>() }
            val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
            val name = stringResource(R.string.metro_running_panel)
            LazyColumn(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp).fillMaxWidth()
                    .graphicsLayer {
                        val p = panelProgress.value.coerceIn(0f, 1f)
                        alpha = p
                        translationY = (1f - p) * MetroMotion.PageTravel.dp.toPx()
                    }.clip(shape).background(RunningSurface)
                    .then(if (panel) Modifier.metroPanelHitArea() else Modifier)
                    .semantics { if (panel) paneTitle = name else hideFromAccessibility() },
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp),
                userScrollEnabled = panel,
            ) {
                items(panelItems, key = { it.motionKey }) { item ->
                    CompositionLocalProvider(LocalMetroPanelInteractive provides panel) {
                        MetroRunningRow(item, posted.notificationFor(item), media, clock, mediaTime, enabled && panel, repository,
                            modifier = Modifier.animateItem(MetroMotion.press(), MetroMotion.layout(), MetroMotion.layout()),
                            onOpened = { onPanelChange(false) }, onOpenApp = onOpenApp)
                    }
                }
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp),
            horizontalArrangement = Arrangement.spacedBy(MetroGap),
        ) {
            val center = RoundedCornerShape(6.dp)
            val right = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 28.dp, bottomEnd = 28.dp)
            Layout(modifier = Modifier.weight(1f).height(56.dp).clipToBounds(), content = {
                Box(Modifier.graphicsLayer {
                    shape = MetroFindClip(findWidth(size.width, CompactFindWidth.toPx(), barProgress.value))
                    clip = true
                }.metroPress(find, findFocus, enabled = enabled, onClick = onFind).background(MetroControl)) {
                    MetroText(find, 18, modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 20.dp)
                        .graphicsLayer { alpha = metroClosedAlpha(barProgress.value) })
                    Icon(painterResource(R.drawable.search_24px), null, Modifier.align(Alignment.CenterStart).size(22.dp)
                        .graphicsLayer {
                            alpha = barProgress.value.coerceIn(0f, 1f)
                            translationX = (if (ltr) 1f else -1f) *
                                ((CompactFindWidth.toPx() - size.width) / 2f)
                        }, tint = Color.White)
                }
                if (barItem != null) {
                    val toggle = stringResource(if (panel) R.string.metro_hide_running else R.string.metro_show_running)
                    val fraction = metroRunningFraction(barItem, media, mediaTime)
                    Box(Modifier.then(if (lead == null) Modifier.semantics { hideFromAccessibility() }
                        else Modifier.metroPress(toggle, center, RunningInk, enabled = enabled) { onPanelChange(!panel) })
                        .clip(center).background(RunningSurface).drawBehind {
                            val progress = fraction() ?: return@drawBehind
                            val height = 4.dp.toPx()
                            drawRect(RunningInk, topLeft = Offset(0f, size.height - height), size = Size(size.width * progress, height))
                        }.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        val text = MetroRunningLabel(barItem, metroRunningTitle(barItem, posted.notificationFor(barItem), media), media, active.size)
                        AnimatedContent(text, contentKey = { it.item.motionKey }, transitionSpec = {
                            fadeIn(MetroMotion.press()) togetherWith fadeOut(MetroMotion.press())
                        }, label = "Metro running item") { shown ->
                            // An exiting label must not retain text after its source becomes private.
                            val note = shown.item as? MetroRunningItem.Notification
                            if (note == null || posted.notificationFor(note) != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        MetroText(shown.title, 18, RunningInk, Modifier.weight(1f, fill = false))
                                        MetroRunningValue(shown.item, shown.media, clock)
                                    }
                                    if (shown.count > 1) MetroText(stringResource(R.string.metro_running_more, shown.count - 1), 16, RunningInk)
                                }
                            }
                        }
                    }
                }
            }) { children, constraints ->
                val width = constraints.maxWidth
                val compact = CompactFindWidth.roundToPx().coerceAtMost(width)
                val gap = MetroGap.roundToPx()
                val finder = children[0].measure(Constraints.fixed(width, constraints.maxHeight))
                val running = children.getOrNull(1)?.measure(Constraints.fixed((width - compact - gap).coerceAtLeast(0), constraints.maxHeight))
                layout(width, constraints.maxHeight) {
                    val findWidth = findWidth(width.toFloat(), compact.toFloat(), barProgress.value).roundToInt()
                    finder.placeRelative(0, 0)
                    running?.placeRelative(findWidth + gap, 0)
                }
            }

            Box(
                Modifier.width(88.dp).height(56.dp).metroPress(edit, right, enabled = enabled && editEnabled, onClick = onEdit)
                    .clip(right).background(MetroControl),
                contentAlignment = Alignment.Center,
            ) { MetroText(edit, 18) }
        }
    }
}

private val MetroRunningItem.motionKey get() = if (this is MetroRunningItem.Notification) "notification:$key" else "media"
private data class MetroRunningLabel(val item: MetroRunningItem, val title: String, val media: MetroMusic, val count: Int)

private fun Map<String, Notification>.notificationFor(item: MetroRunningItem): Notification? =
    (item as? MetroRunningItem.Notification)?.key?.let(::get)?.takeUnless { it.isRedacted }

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
    mediaTime: () -> Long,
    enabled: Boolean,
    repository: NotificationRepository,
    modifier: Modifier,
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
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp)) {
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
        if (showTrack) {
            val fraction = metroRunningFraction(item, media, mediaTime)
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp)
            .clip(RoundedCornerShape(3.dp)).background(RunningInk.copy(alpha = 0.15f))
            .drawBehind {
                fraction()?.let { drawRect(RunningInk, size = Size(size.width * it, size.height)) }
            })
        }
    }
}

@Composable
private fun metroRunningFraction(item: MetroRunningItem, media: MetroMusic, mediaTime: () -> Long): () -> Float? = when (item) {
    is MetroRunningItem.Notification -> {
        val fraction = animateFloatAsState(item.fraction ?: 0f, MetroMotion.progress(), label = "Metro progress")
        val read: () -> Float? = { if (item.fraction == null) null else fraction.value.coerceIn(0f, 1f) }
        read
    }
    MetroRunningItem.Media -> {
        val duration = media.duration?.takeIf { it > 0L }
        val anchor = media.position
        val read: () -> Float? = {
            if (duration != null && anchor != null) (anchor.at(mediaTime()).toDouble() / duration).coerceIn(0.0, 1.0).toFloat() else null
        }
        read
    }
}
