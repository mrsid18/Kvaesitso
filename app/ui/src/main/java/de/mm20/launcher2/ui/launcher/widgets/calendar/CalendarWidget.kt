package de.mm20.launcher2.ui.launcher.widgets.calendar

import android.icu.text.DateFormat
import android.icu.util.Calendar
import android.icu.util.ULocale
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.LineIcon
import de.mm20.launcher2.ui.launcher.pages.PageIcons
import de.mm20.launcher2.ui.launcher.widgets.WidgetLine
import de.mm20.launcher2.ui.launcher.widgets.notes.LocalOnAsk
import de.mm20.launcher2.ui.locals.LocalCalendarSystems
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.widgets.CalendarWidget
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val RowHeight = 48.dp
private const val MAX_MARKS = 5

@Composable
fun CalendarWidget(
    widget: CalendarWidget,
) {
    val vm: CalendarWidgetVM = viewModel(key = "calendar-widget-${widget.id}")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = LocalSnackbarHostState.current
    val onAsk = LocalOnAsk.current

    LaunchedEffect(widget) {
        vm.updateWidget(widget)
    }

    val today by vm.today.collectAsStateWithLifecycle()
    val week by vm.week.collectAsStateWithLifecycle()
    val missing by vm.missingPermissions.collectAsStateWithLifecycle()
    val date = pickedDay(vm.picked, today)
    // The last read can be from yesterday
    val day = week?.find { it.date == date }
    val strings = remember(week) { vm.strings() }
    val calendar = LocalCalendarSystems.current[0]!!
    val timeWidth = with(LocalDensity.current) { 72.sp.toDp() }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = RowHeight)
                    .clickable(
                        onClickLabel = stringResource(R.string.calendar_widget_open_calendar),
                        role = Role.Button,
                    ) { vm.openCalendar(context, date) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    formatDay(calendar, date, "EEEEMMMd"),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Hangs out by its padding, so that the icon lines up with the edge
            IconButton(onClick = { vm.createEvent(context, date) }, Modifier.offset(x = 12.dp)) {
                Icon(
                    painterResource(R.drawable.add_24px),
                    contentDescription = stringResource(R.string.calendar_widget_create_event),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        for (group in missing) {
            val text = if (group == PermissionGroup.Calendar) R.string.minimal_allow_calendar else R.string.minimal_allow_tasks
            WidgetLine(stringResource(text)) {
                val activity = context as? AppCompatActivity ?: return@WidgetLine
                onAsk()
                vm.requestPermission(activity, group)
            }
        }

        day?.events?.forEach { event ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = RowHeight)
                    .clickable(role = Role.Button) { vm.open(context, event.key) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    eventLabel(event, date, strings),
                    Modifier.width(timeWidth).padding(end = 8.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    event.title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        day?.todos?.forEach { todo ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = RowHeight)
                    .toggleable(todo.done, role = Role.Checkbox) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        scope.launch {
                            if (!vm.toggle(context, todo)) {
                                snackbarHostState.showSnackbar(context.getString(R.string.minimal_plans_failed))
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(timeWidth)) {
                    LineIcon(if (todo.done) PageIcons.Ticked else PageIcons.Box, MaterialTheme.colorScheme.onSurfaceVariant, 2f)
                }
                Text(
                    todo.title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Light,
                    color = if (todo.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Without access, "nothing planned" would be a guess
        if (day != null && missing.isEmpty() && day.events.isEmpty() && day.todos.isEmpty()) {
            Box(Modifier.heightIn(min = RowHeight), contentAlignment = Alignment.CenterStart) {
                Text(
                    stringResource(R.string.calendar_widget_nothing_planned),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        WeekStrip(week, today, date, calendar) {
            if (it != date) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                vm.picked = it
            }
        }
    }
}

/** Seven days to tap or slide over. Long marks over a day are its events, short ones its open to-dos. */
@Composable
private fun WeekStrip(
    week: List<PlanDay>?,
    today: LocalDate,
    date: LocalDate,
    calendar: Calendar,
    onPick: (LocalDate) -> Unit,
) {
    val locale = Locale.getDefault()
    val index = (date.toEpochDay() - today.toEpochDay()).toInt()
    val picked = week?.find { it.date == date }
    val spoken = listOfNotNull(
        formatDay(calendar, date, "EEEEMMMMd"),
        picked?.events?.size?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.minimal_plans_events, it, it.toString()) },
        picked?.open?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.minimal_plans_todos, it, it.toString()) },
    ).joinToString()
    val label = stringResource(R.string.minimal_plans_day)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pick by rememberUpdatedState { i: Int -> onPick(today.plusDays(i.toLong())) }

    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..(PLAN_DAYS - 1).toFloat(), PLAN_DAYS - 2)
                setProgress { pick(it.roundToInt().coerceIn(0, PLAN_DAYS - 1)); true }
            }
            .pointerInput(rtl) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var dragging = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        // Scrolling took it
                        if (change.isConsumed) break
                        if (!change.pressed) {
                            if (!dragging) pick(dayAt(down.position.x, size.width, rtl))
                            change.consume()
                            break
                        }
                        if (!dragging) {
                            val moved = change.position - down.position
                            if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                            // Up or down is for the scrolling
                            if (abs(moved.y) > abs(moved.x)) break
                            dragging = true
                        }
                        // All of it from here on, so that the page isn't swiped away
                        change.consume()
                        pick(dayAt(change.position.x, size.width, rtl))
                    }
                }
            },
    ) {
        for (i in 0 until PLAN_DAYS) {
            val selected = i == index
            val color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            val plan = week?.find { it.date == today.plusDays(i.toLong()) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier.height(46.dp).padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val events = plan?.events?.size ?: 0
                    repeat((events + (plan?.open ?: 0)).coerceAtMost(MAX_MARKS)) { n ->
                        Spacer(Modifier.size(if (n < events) 22.dp else 8.dp, 4.dp).background(color, RoundedCornerShape(2.dp)))
                    }
                }
                // The line under the week, thick at the picked day
                Box(Modifier.fillMaxWidth().height(6.dp), contentAlignment = Alignment.Center) {
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(if (selected) 6.dp else 2.dp)
                            .background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(if (selected) 3.dp else 0.dp))
                    )
                }
                Text(
                    today.plusDays(i.toLong()).dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    Modifier.padding(top = 6.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Normal,
                    color = color,
                )
            }
        }
    }
}

private fun formatDay(calendar: Calendar, day: LocalDate, skeleton: String): String =
    DateFormat.getInstanceForSkeleton(calendar, skeleton, ULocale.getDefault())
        .format(Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant()))
