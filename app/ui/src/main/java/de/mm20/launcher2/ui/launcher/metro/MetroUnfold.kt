package de.mm20.launcher2.ui.launcher.metro

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.ui.R
import org.koin.compose.currentKoinScope

internal enum class MetroUnfoldMode { Hold, Inbox, Agenda, Weather, Player }

internal data class MetroUnfolded(val id: String, val mode: MetroUnfoldMode)

internal fun MetroDetails.mode() = when (this) {
    is MetroDetails.Inbox -> MetroUnfoldMode.Inbox
    is MetroDetails.Agenda -> MetroUnfoldMode.Agenda
    is MetroDetails.Weather -> MetroUnfoldMode.Weather
    is MetroDetails.Player -> MetroUnfoldMode.Player
}

// Claim the panel's hit area without consuming its rows' taps or scrolls.
internal fun Modifier.metroPanelHitArea() = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

@Composable
internal fun MetroUnfold(
    tile: SheetTile,
    name: String,
    mode: MetroUnfoldMode,
    content: MetroTileContent,
    ink: Color,
    background: Color,
    context: Context,
    onClose: () -> Unit,
    onOpen: (IntRect?) -> Unit,
    onMove: () -> Unit,
    onShortcut: (AppShortcut) -> Boolean,
    onPermission: (PermissionGroup) -> Unit,
) {
    val app = tile.app
    val close = stringResource(R.string.metro_fold_back)
    var failure by remember { mutableStateOf(false) }
    val interactive = LocalMetroPanelInteractive.current
    Column(Modifier.fillMaxSize().then(if (interactive) Modifier.metroPanelHitArea() else Modifier)
        .semantics { paneTitle = name }.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MetroText(name, 26, ink, Modifier.weight(1f).semantics { heading() }, weight = FontWeight.SemiBold)
            MetroIconAction(R.drawable.close_24px, close, ink, onClick = onClose)
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp, bottom = 4.dp)) {
            when (mode) {
                MetroUnfoldMode.Hold -> {
                    val shortcuts = metroShortcuts(app)
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = interactive)) {
                        if (shortcuts?.isEmpty() == true && app != null) {
                            MetroActionRow(stringResource(R.string.metro_app_info), null, ink) {
                                // The profile can lock or disappear while the menu is open.
                                try {
                                    app.app.openAppDetails(context)
                                    onClose()
                                } catch (_: SecurityException) {
                                    failure = true
                                } catch (_: android.content.ActivityNotFoundException) {
                                    failure = true
                                } catch (_: IllegalStateException) {
                                    failure = true
                                }
                            }
                        }
                        shortcuts.orEmpty().forEach { shortcut ->
                            key(shortcut.key) {
                                MetroActionRow(shortcut.labelOverride ?: shortcut.label, null, ink) {
                                    if (onShortcut(shortcut)) onClose() else failure = true
                                }
                            }
                        }
                        content.permission?.let { permission ->
                            val label = when (permission) {
                                PermissionGroup.Calendar -> R.string.metro_allow_calendar
                                PermissionGroup.Tasks -> R.string.metro_allow_tasks
                                PermissionGroup.Location -> R.string.metro_allow_location
                                PermissionGroup.Contacts -> R.string.metro_allow_contacts
                                else -> R.string.metro_allow_notifications
                            }
                            MetroActionRow(stringResource(label), null, ink) { onPermission(permission) }
                        }
                    }
                }
                MetroUnfoldMode.Inbox -> MetroInboxPanel(content.details as? MetroDetails.Inbox, ink, background, context, onClose)
                MetroUnfoldMode.Agenda -> {
                    val agenda = content.details as? MetroDetails.Agenda
                    if (agenda == null) MetroEmptyDetails(ink) else
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = interactive)) {
                            agenda.rows.forEach { row ->
                                key(row.entry.key) {
                                    MetroActionRow(row.title, row.supporting, ink) {
                                        if (row.entry.open(context, app?.app?.componentName?.packageName)) onClose() else failure = true
                                    }
                                }
                            }
                        }
                }
                MetroUnfoldMode.Weather -> {
                    val weather = content.details as? MetroDetails.Weather
                    if (weather == null || weather.hours.isEmpty()) MetroEmptyDetails(ink)
                    else MetroHourlyWeather(weather.hours, ink)
                }
                MetroUnfoldMode.Player -> {
                    val music = (content.details as? MetroDetails.Player)?.music
                    if (music == null) MetroEmptyDetails(ink) else MetroPlayer(music, ink)
                }
            }
        }
        if (failure) MetroText(stringResource(R.string.metro_action_failed), 14, ink,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
            if (mode == MetroUnfoldMode.Hold) {
                MetroActionButton(stringResource(R.string.metro_move_or_resize), ink, background, Modifier.weight(1f), onClick = onMove)
            }
            val label = stringResource(R.string.metro_open)
            val button = RoundedCornerShape(6.dp)
            Box(Modifier.weight(1f).heightIn(min = 48.dp).metroLaunchSource(label, button, background, onClick = onOpen)
                .clip(button).background(ink).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                MetroText(label, 17, background, weight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun metroShortcuts(app: MetroApp?): List<AppShortcut>? {
    if (app == null) return emptyList()
    val koin = currentKoinScope()
    val owner = LocalLifecycleOwner.current
    return produceState<List<AppShortcut>?>(null, app, owner, koin) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            koin.get<AppShortcutRepository>().findMany(user = app.app.user, manifest = true, dynamic = true,
                pinned = true, limit = 3, packageName = app.app.componentName.packageName).collect { value = it }
        }
    }.value
}

@Composable
internal fun MetroEmptyDetails(ink: Color) {
    MetroText(stringResource(R.string.metro_no_live_content), 16, ink, Modifier.padding(vertical = 8.dp))
}

@Composable
internal fun MetroActionRow(title: String, supporting: String?, ink: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val label = if (supporting == null) title else stringResource(R.string.metro_tile_details, title, supporting)
    val input = if (onClick == null) Modifier else Modifier.metroPress(label, RoundedCornerShape(6.dp), ink, onClick = onClick)
    Column(modifier.fillMaxWidth().heightIn(min = 60.dp).then(input).padding(vertical = 5.dp),
        verticalArrangement = Arrangement.Center) {
        MetroText(title, 18, ink, weight = FontWeight.SemiBold)
        supporting?.let { MetroText(it, 16, ink) }
    }
}

@Composable
internal fun MetroActionButton(label: String, fill: Color, ink: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(modifier.heightIn(min = 48.dp).metroPress(label, shape, ink, enabled, onClick = onClick)
        .clip(shape).background(fill.copy(alpha = if (enabled) 1f else 0.2f)).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        MetroText(label, 17, if (enabled) ink else fill, weight = FontWeight.SemiBold, lines = 2)
    }
}

@Composable
private fun MetroIconAction(icon: Int, label: String, ink: Color, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).metroPress(label, RoundedCornerShape(6.dp), ink, onClick = onClick),
        contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, tint = ink) }
}

@Composable
private fun MetroHourlyWeather(hours: List<MetroHour>, ink: Color) {
    Row(Modifier.fillMaxSize().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(MetroGap),
        verticalAlignment = Alignment.Bottom) {
        hours.forEach { hour ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetroText(hour.temperature, 15, ink)
                        Box(Modifier.fillMaxWidth().fillMaxHeight(0.18f + 0.62f * hour.height)
                            .clip(RoundedCornerShape(4.dp)).background(ink))
                    }
                }
                MetroText(hour.time, 13, ink, Modifier.clearAndSetSemantics { contentDescription = hour.spokenTime })
            }
        }
    }
}

@Composable
private fun MetroPlayer(music: MetroMusic, ink: Color) {
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterEnd) {
            val size = minOf(maxHeight, maxWidth * 0.56f, 196.dp)
            MetroArtwork(music.art, Modifier.size(size))
            val state = when (music.state) {
                PlaybackState.Playing -> stringResource(R.string.metro_playing)
                PlaybackState.Paused -> stringResource(R.string.metro_paused)
                PlaybackState.Stopped -> null
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.42f).padding(bottom = 8.dp)) {
                music.title?.let { MetroText(it, 18, ink, weight = FontWeight.SemiBold, lines = 2) }
                music.artist?.let { MetroText(it, 16, ink) }
                state?.let { MetroText(it, 16, ink) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
            if (music.actions.skipToPrevious) MetroIconAction(R.drawable.skip_previous_24px,
                stringResource(R.string.metro_previous_track), ink) { music.previous() }
            if (music.state == PlaybackState.Playing && music.actions.pause) MetroIconAction(R.drawable.pause_24px,
                stringResource(R.string.metro_pause), ink) { music.pause() }
            if (music.state != PlaybackState.Playing && music.actions.play) MetroIconAction(R.drawable.play_arrow_24px,
                stringResource(R.string.metro_play), ink) { music.play() }
            if (music.actions.skipToNext) MetroIconAction(R.drawable.skip_next_24px,
                stringResource(R.string.metro_next_track), ink) { music.next() }
        }
    }
}
