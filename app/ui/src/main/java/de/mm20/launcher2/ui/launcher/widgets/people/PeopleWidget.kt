package de.mm20.launcher2.ui.launcher.widgets.people

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.HoldMillis
import de.mm20.launcher2.ui.launcher.pages.HomeRow
import de.mm20.launcher2.ui.launcher.pages.LineIcon
import de.mm20.launcher2.ui.launcher.pages.LocalPageTone
import de.mm20.launcher2.ui.launcher.pages.PageIcons
import de.mm20.launcher2.ui.launcher.pages.people.PEOPLE_ROWS
import de.mm20.launcher2.ui.launcher.pages.people.PeopleVM
import de.mm20.launcher2.ui.launcher.pages.people.PersonEntry
import de.mm20.launcher2.ui.launcher.pages.people.PersonIcon
import de.mm20.launcher2.ui.launcher.pages.people.choiceSlots
import de.mm20.launcher2.ui.launcher.widgets.notes.LocalOnAsk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Opens search for contacts. Null where widgets are shown outside the launcher. */
internal val LocalSearchContacts = compositionLocalOf<(() -> Unit)?> { null }

/** Where the page around the widgets gets pressed, in root coordinates. Null if nothing tells. */
internal val LocalPagePresses = compositionLocalOf<Flow<Offset>?> { null }

private val HeldShift = 12.dp

/** What a tapped or held name offers. */
private enum class PersonAction(@StringRes val label: Int) {
    Message(R.string.minimal_person_message),
    Call(R.string.minimal_person_call),
    VideoCall(R.string.minimal_person_video_call),
    CallHistory(R.string.minimal_person_call_history),
}

/** Where the hold is: the held row, the one under the finger, the one pressed that may still become a hold. */
private class PeopleHold {
    var held by mutableIntStateOf(-1)
    var over by mutableIntStateOf(-1)
    var pressed by mutableIntStateOf(-1)

    val active get() = held >= 0

    fun close() {
        held = -1
        over = -1
    }
}

/**
 * Who is waiting for you, and who called. Tapping or holding a name shows what can be done, a tap alone
 * never calls. There are always six places, so that the choices never change the height.
 */
@Composable
internal fun PeopleWidget() {
    val vm = viewModel<PeopleVM>()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val onAsk = LocalOnAsk.current
    val searchContacts = LocalSearchContacts.current
    val presses = LocalPagePresses.current
    val onPage = LocalPageTone.current != null

    val people by vm.people.collectAsStateWithLifecycle()
    val calls by vm.calls.collectAsStateWithLifecycle()
    val missing by vm.missingPermission.collectAsStateWithLifecycle()

    /** 0 People, 1 Calls */
    var tab by remember { mutableIntStateOf(0) }
    val onPeople = tab == 0
    val loaded = if (onPeople) people else calls
    // Calls have nothing to do with notifications
    val group = missing.takeUnless { !onPeople && it == PermissionGroup.Notifications }
    // Without access, "no calls" or "nobody here" would be a guess
    val unknown = group == PermissionGroup.CallLog || (onPeople && group == PermissionGroup.Notifications)

    val hold = remember { PeopleHold() }
    val rowsBounds = remember { mutableStateOf(Rect.Zero) }

    BackHandler(hold.active) { hold.close() }
    // Whatever the choices were for is gone when these change. Notes change every minute, which is no reason
    val keys = loaded?.map { it.key }
    LaunchedEffect(keys, tab) { hold.close() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { hold.close() }
    LaunchedEffect(presses, hold.active) {
        if (hold.active) presses?.collect { if (!rowsBounds.value.contains(it)) hold.close() }
    }

    fun perform(action: PersonAction, person: PersonEntry) {
        when (action) {
            PersonAction.Message -> vm.message(context, person)
            PersonAction.Call -> vm.call(context, person, onAsk)
            PersonAction.VideoCall -> vm.videoCall(context, person, onAsk)
            PersonAction.CallHistory -> vm.openCallHistory(context)
        }
    }

    val rows by rememberUpdatedState(loaded.orEmpty())
    val slots = remember(hold.held) {
        choiceSlots(hold.held, PersonAction.entries.size).map { it?.let(PersonAction.entries::get) }
    }

    val typography = MaterialTheme.typography
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val nameStyle = if (onPage) typography.headlineMedium else typography.titleLarge
    val rowHeight = with(LocalDensity.current) { max(48.dp, nameStyle.fontSize.toDp() * 1.5f) }
    val rowPx by rememberUpdatedState(with(LocalDensity.current) { rowHeight.toPx() })
    val currentSlots by rememberUpdatedState(slots)

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                listOf(R.string.minimal_people, R.string.minimal_calls).forEachIndexed { i, name ->
                    val selected = tab == i
                    Box(
                        Modifier
                            .weight(1f, fill = false)
                            .heightIn(min = 48.dp)
                            .selectable(selected, role = Role.Tab) {
                                hold.close()
                                tab = i
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(name),
                            style = if (onPage) typography.titleLarge else typography.titleMedium,
                            fontWeight = if (selected) FontWeight.W600 else FontWeight.W300,
                            color = if (selected) ink else muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (searchContacts != null) HeaderButton(R.string.minimal_search_contacts, PageIcons.Search, 2f) {
                hold.close()
                searchContacts()
            }
            HeaderButton(R.string.minimal_keypad, PageIcons.Keypad, 3f) {
                hold.close()
                vm.openKeypad(context)
            }
        }

        val allow = when (group) {
            PermissionGroup.CallLog -> R.string.minimal_allow_call_log
            PermissionGroup.Contacts -> R.string.minimal_allow_contacts
            PermissionGroup.Notifications -> R.string.minimal_allow_notifications
            else -> null
        }
        if (allow != null) Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) {
                    hold.close()
                    val activity = context as? AppCompatActivity ?: return@clickable
                    onAsk()
                    group?.let { vm.requestPermission(activity, it) }
                }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                stringResource(allow),
                style = typography.bodyLarge,
                fontWeight = FontWeight.W500,
                color = ink,
                textDecoration = TextDecoration.Underline,
            )
        }

        // The room is kept while loading and when empty, so that nothing below moves. Not under the line
        // that asks for access, where it would only be a hole.
        val showChoices = stringResource(R.string.minimal_show_choices)
        val compact = allow != null && loaded?.isEmpty() == true
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (compact) Modifier else Modifier.height(rowHeight * PEOPLE_ROWS))
                .onGloballyPositioned { rowsBounds.value = it.boundsInRoot() }
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    fun rowAt(y: Float) = (y / rowPx).toInt().coerceIn(0, PEOPLE_ROWS - 1)

                    /** Finger released on [row] while the choices are open. */
                    fun release(row: Int, sticky: Boolean) {
                        val person = rows.getOrNull(hold.held)
                        val action = currentSlots[row]
                        when {
                            person == null -> hold.close()
                            action != null -> { perform(action, person); hold.close() }
                            row == hold.held && !sticky -> hold.over = -1 // lifting on the name keeps the choices
                            else -> hold.close()
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = rowAt(down.position.y)
                        val sticky = hold.active
                        // Not ours: nothing here to press, so the page gets the touch whole
                        if (rows.isEmpty() || (!sticky && rows.getOrNull(start) == null)) return@awaitEachGesture
                        // Keeps the page's tap and long press out. Scrolling and swiping don't need an unconsumed down.
                        down.consume()
                        if (sticky) hold.over = start else hold.pressed = start
                        // 0 = pending, 1 = released, 2 = moved or taken over
                        var result = 0
                        var releasedAt = 0
                        try {
                            withTimeoutOrNull(HoldMillis) {
                                while (result == 0) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    if (change == null || change.isConsumed ||
                                        (change.position - down.position).getDistance() > slop
                                    ) result = 2
                                    else if (change.changedToUpIgnoreConsumed()) {
                                        change.consume()
                                        result = 1
                                        releasedAt = rowAt(change.position.y)
                                    }
                                }
                            }
                        } finally {
                            hold.pressed = -1
                        }
                        when (result) {
                            1 -> {
                                if (releasedAt != start) hold.over = -1
                                else if (sticky) release(start, true)
                                else {
                                    hold.held = start
                                    hold.over = -1
                                }
                                return@awaitEachGesture
                            }
                            // Scrolling or leaving the page
                            2 -> {
                                hold.close()
                                return@awaitEachGesture
                            }
                        }
                        // Held long enough: from here on the finger is ours
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!sticky) hold.held = start
                        hold.over = start
                        var row = start
                        var change: PointerInputChange = down
                        while (true) {
                            val event = awaitPointerEvent()
                            change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // The system took the gesture over, e.g. for back. This isn't a lift.
                            if (!change.pressed && change.isConsumed) {
                                hold.close()
                                break
                            }
                            change.consume()
                            row = rowAt(change.position.y)
                            if (row != hold.over && !change.changedToUpIgnoreConsumed()) {
                                hold.over = row
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                        }
                        if (hold.active) {
                            if (change.changedToUpIgnoreConsumed()) release(row, sticky) else hold.close()
                        }
                    }
                }
                .padding(horizontal = 16.dp)
        ) {
            if (loaded != null && loaded.isEmpty()) {
                if (!unknown) Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.CenterStart) {
                    Text(
                        stringResource(if (onPeople) R.string.minimal_people_empty else R.string.minimal_calls_empty),
                        style = typography.bodyLarge,
                        color = muted,
                    )
                }
            } else if (loaded != null) {
                val holding = hold.active
                val heldPerson = loaded.getOrNull(hold.held)
                for (i in 0 until PEOPLE_ROWS) {
                    val person = loaded.getOrNull(i)
                    val action = slots[i]
                    val isHeld = hold.held == i
                    val rowModifier = when {
                        person == null && action == null -> Modifier.clearAndSetSemantics { }
                        holding && !isHeld && action == null -> Modifier.clearAndSetSemantics { }
                        else -> Modifier.semantics(mergeDescendants = true) {
                            role = Role.Button
                            onClick(if (holding) null else showChoices) {
                                if (!holding) {
                                    hold.held = i
                                    hold.over = -1
                                } else {
                                    if (action != null && heldPerson != null) perform(action, heldPerson)
                                    hold.close()
                                }
                                true
                            }
                        }
                    }
                    HomeRow(
                        rowModifier.graphicsLayer { translationX = if (isHeld) HeldShift.toPx() else 0f },
                        person?.first.orEmpty(),
                        person?.weight ?: FontWeight.W300,
                        badge = null,
                        slot = action?.let { stringResource(it.label) },
                        holding = holding,
                        isHeld = isHeld,
                        toward = if (holding) (hold.held - i).let { if (it > 0) 1 else if (it < 0) -1 else 0 } else 0,
                        distance = if (holding) abs(hold.held - i) else 0,
                        pressed = hold.pressed == i,
                        lit = hold.over == i && action != null,
                        ink = ink,
                        fontSize = nameStyle.fontSize,
                        height = rowHeight,
                        rest = if (isHeld) "" else person?.rest.orEmpty(),
                        restColor = muted,
                        trailing = if (person != null && !isHeld) personNote(person) else null,
                        fontFamily = nameStyle.fontFamily ?: FontFamily.Default,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(@StringRes label: Int, path: String, weight: Float, onClick: () -> Unit) {
    val description = stringResource(label)
    IconButton(onClick, Modifier.semantics { contentDescription = description }) {
        LineIcon(path, MaterialTheme.colorScheme.onSurface, weight)
    }
}

/** The note and icon at the right end of a row, bolder when they wait for the user. */
private fun personNote(person: PersonEntry): @Composable RowScope.() -> Unit = {
    val color = if (person.due) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.align(Alignment.CenterVertically).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            person.note,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (person.due) FontWeight.W600 else FontWeight.W400,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
        val icon = when (person.icon) {
            PersonIcon.Message -> R.drawable.minimal_ic_message
            PersonIcon.Missed -> R.drawable.minimal_ic_missed
            PersonIcon.Incoming -> R.drawable.minimal_ic_incoming
            PersonIcon.Outgoing -> R.drawable.minimal_ic_outgoing
            null -> null
        }
        if (icon != null) Icon(
            painterResource(icon),
            contentDescription = if (person.icon == PersonIcon.Missed) stringResource(R.string.minimal_missed_call) else null,
            modifier = Modifier.padding(start = 8.dp).size(18.dp),
            tint = color,
        )
    }
}
