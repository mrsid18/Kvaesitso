package de.mm20.launcher2.ui.launcher.metro

import android.content.Intent
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.base.LocalTime
import de.mm20.launcher2.ui.launcher.today.BriefPart
import de.mm20.launcher2.ui.launcher.today.BriefStyle
import de.mm20.launcher2.ui.launcher.today.BriefText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The flat surface of a tile: its fill, its corners, and a slight give under the finger. What is on it is
 * read out as [label] alone. A [panel] lies over the tile and is read out in its place.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MetroTileSurface(
    fill: Color,
    shape: Shape,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    holdLabel: String? = null,
    onHold: (() -> Unit)? = null,
    panel: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.975f else 1f, tween(MetroPressMs), label = "press")
    Box(
        modifier
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(shape)
            .background(fill),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // Under a panel the tile still takes touches, but screen readers pass over it
                .then(
                    if (panel == null) Modifier.semantics { contentDescription = label }
                    else Modifier.clearAndSetSemantics { }
                )
                .combinedClickable(
                    interactionSource = source,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClickLabel = holdLabel,
                    onLongClick = onHold?.let {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            it()
                        }
                    },
                ),
        ) {
            Box(Modifier.fillMaxSize().clearAndSetSemantics { }, content = content)
        }
        panel?.invoke()
    }
}

/**
 * An app on a tile. Small: its icon. Medium and wide: its name too, and with notifications their
 * count as the big number, the icon moving to the corner. Notifications without a count are a dot.
 */
@Composable
internal fun BoxScope.MetroAppFace(app: MetroApp, size: MetroTileSize, badge: Int?, ink: Color, numeral: TextUnit) {
    val big = size != MetroTileSize.Small
    // 0 stands for notifications without a count
    val count = badge?.takeIf { it > 0 }
    if (big && count != null) {
        Text(
            if (count > 99) "99+" else count.toString(),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 8.dp),
            color = ink,
            style = metroNumeralStyle(numeral),
            maxLines = 1,
        )
        MetroAppIcon(app.app, 24.dp, ink, Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 14.dp))
    } else {
        MetroAppIcon(app.app, 34.dp, ink, Modifier.align(Alignment.Center))
    }
    if (big) MetroTileLine(app.label, ink)
    if (!big && count != null) Text(
        if (count > 99) "99+" else count.toString(),
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp),
        color = ink,
        style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W600, fontSize = 13.sp),
    )
    if (badge == 0) Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(8.dp).background(ink, CircleShape))
}

/** The clock tile. On its own, so that only it follows the seconds of the time it reads out. */
@Composable
internal fun MetroClockTile(
    fill: Color,
    shape: Shape,
    ink: Color,
    numeral: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = DateUtils.formatDateTime(
        LocalContext.current,
        LocalTime.current,
        DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE,
    )
    MetroTileSurface(fill, shape, "${stringResource(R.string.metro_clock)}. $now", onClick, modifier) {
        MetroClockFace(ink, numeral)
    }
}

/** The clock: the time as the big number, as large as its tile takes, the date under it. */
@Composable
private fun BoxScope.MetroClockFace(ink: Color, numeral: TextUnit) {
    val context = LocalContext.current
    val now = Instant.ofEpochMilli(LocalTime.current).atZone(ZoneId.systemDefault())
    val locale = Locale.getDefault()
    val is24Hour = DateFormat.is24HourFormat(context)
    // Without am and pm, which the big number has no room for
    val time = remember(is24Hour) { DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm", locale) }
    val date = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
        BasicText(
            time.format(now),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            style = metroNumeralStyle(numeral).copy(color = ink, lineHeight = 1.em),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(maxFontSize = numeral),
        )
        Text(date.format(now), color = ink, style = MetroLineStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The sentence about today on its tile. Without one, the tile looks like an app. */
@Composable
internal fun BoxScope.MetroTodayFace(brief: List<BriefPart>, fill: Color, ink: Color) {
    if (brief.isEmpty()) {
        Icon(
            painterResource(R.drawable.today_24px),
            contentDescription = null,
            modifier = Modifier.align(Alignment.Center).size(34.dp),
            tint = ink,
        )
        MetroTileLine(stringResource(R.string.widget_name_today), ink)
        return
    }
    val muted = metroMutedInk(fill)
    val style = BriefStyle(
        ink = ink,
        background = metroSolid(fill),
        muted = muted,
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.W500,
        boldWeight = FontWeight.W700,
        letterSpacing = 0.em,
        lineHeight = 1.3.em,
        minSize = 13.sp,
        maxSize = 18.sp,
    )
    Box(Modifier.fillMaxSize().padding(14.dp)) {
        BriefText(brief, style, rememberUpdatedState(muted), interactive = false)
    }
}

/** What a tap on the clock does: the alarms of the clock app */
internal fun metroOpenClock(context: android.content.Context) {
    context.tryStartActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun BoxScope.MetroTileLine(text: String, ink: Color) {
    Text(
        text,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 12.dp, bottom = 12.dp),
        color = ink,
        style = MetroLineStyle,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A held app, unfolded over the top of the sheet: its shortcuts, as many as fit in [rows], and buttons
 * for App info and to pin it to home or unpin it.
 */
@Composable
internal fun MetroUnfolded(
    app: MetroApp,
    fill: Color,
    rows: Int,
    loadShortcuts: suspend () -> List<AppShortcut>,
    loadPinned: suspend () -> Boolean,
    onOpenShortcut: (AppShortcut) -> Unit,
    onOpenInfo: () -> Unit,
    onTogglePin: (pinned: Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = metroInk(fill)
    var shortcuts by remember(app) { mutableStateOf<List<AppShortcut>?>(null) } // null while loading
    var pinned by remember(app) { mutableStateOf<Boolean?>(null) } // null while loading
    LaunchedEffect(app) {
        pinned = loadPinned()
        shortcuts = loadShortcuts()
    }
    Column(modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                app.label,
                modifier = Modifier.weight(1f),
                color = ink,
                style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W600, fontSize = 26.sp, letterSpacing = (-0.02).em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val fold = stringResource(R.string.metro_fold_back)
            Box(
                Modifier
                    .offset(x = 10.dp)
                    .size(44.dp)
                    .clickable(role = Role.Button, onClickLabel = fold, onClick = onClose)
                    .semantics { contentDescription = fold },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.close_24px), null, Modifier.size(22.dp), tint = ink)
            }
        }
        Spacer(Modifier.height(8.dp))
        val shortcutStyle = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W600, fontSize = 18.sp, lineHeight = 24.sp)
        if (shortcuts?.isEmpty() == true) {
            Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    stringResource(R.string.minimal_no_shortcuts, app.label),
                    color = metroMutedInk(fill),
                    style = shortcutStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        for (shortcut in shortcuts.orEmpty().take(rows)) {
            Box(
                Modifier.fillMaxWidth().height(60.dp).clickable(role = Role.Button) { onOpenShortcut(shortcut) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    shortcut.label,
                    color = ink,
                    style = shortcutStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MetroPanelButton(stringResource(R.string.menu_app_info), ink, fill, onOpenInfo, Modifier.weight(1f))
            MetroPanelButton(
                pinned?.let { stringResource(if (it) R.string.minimal_apps_unpin else R.string.minimal_apps_pin) }.orEmpty(),
                ink, fill, { pinned?.let(onTogglePin) }, Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetroPanelButton(text: String, ink: Color, fill: Color, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(ink)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = fill,
            style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W600, fontSize = 17.sp, textAlign = TextAlign.Center),
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 17.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
