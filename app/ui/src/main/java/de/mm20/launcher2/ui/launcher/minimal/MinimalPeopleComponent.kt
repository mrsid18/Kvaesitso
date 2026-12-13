package de.mm20.launcher2.ui.launcher.minimal

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.minimal.MinimalMotion.out
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private val PersonRowHeight = 54.dp
private val MinRowHeight = 40.dp // rows shrink down to this on short screens
private val EdgePadding = 28.dp // as on home
private val TabHeight = 48.dp
private val HintGap = 12.dp
private val HintHeight = 32.dp
private val ToggleBand = 60.dp // 56 dp row and 4 dp above it
private val FooterHeight = 48.dp
private val ReadableSentence = 96.dp
private val TabSlide = 48.dp
private val TabSwipeDistance = 56.dp // a slow swipe has to get this far
private val TabSwipeSpeed = 300.dp // per second, a quick one doesn't
private const val SaidMillis = 1500L
private const val NoHold = 60_000L // how long a press on a row that can't be held waits for its lift

/** What a held name offers. */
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

private class Quick(
    @StringRes val label: Int,
    val icon: Int,
    val on: Boolean,
    val role: Role,
    @StringRes val state: Int?,
    val onClick: () -> Unit,
)

/**
 * Swipe right from home: who is waiting for you, and who called. Same hold gesture as the app list.
 * The sentence, the rows and the quick toggles all fit one screen, so nothing scrolls.
 */
internal object MinimalPeopleComponent : ScaffoldComponent() {
    override val drawBackground = false
    override val showSearchBar = false
    override val isAtTop: androidx.compose.runtime.MutableState<Boolean?> = mutableStateOf(true)
    override val isAtBottom: androidx.compose.runtime.MutableState<Boolean?> = mutableStateOf(true)

    override val darkSystemBarIcons: Boolean
        get() = !MinimalThemes.now().isDark

    override val homeBackdrop: Modifier
        get() = Modifier.minimalBackground(MinimalThemes.now())

    /** 0 People, 1 Calls */
    private var tab by mutableIntStateOf(0)

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        tab = 0
        super.onDismiss(state)
    }

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm = viewModel<MinimalPeopleVM>()
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val tone = remember(isActive, MinimalThemes.current) { MinimalThemes.now() }
        val mutedState = rememberUpdatedState(tone.muted)

        val people by vm.people.collectAsStateWithLifecycle()
        val calls by vm.calls.collectAsStateWithLifecycle()
        val peopleBrief by vm.peopleBrief.collectAsStateWithLifecycle()
        val callsBrief by vm.callsBrief.collectAsStateWithLifecycle()
        val missing by vm.missingPermission.collectAsStateWithLifecycle()
        val toggles = rememberMinimalToggles(isActive)

        val onPeople = tab == 0
        val loaded = if (onPeople) people else calls
        // Without access, "no missed calls" or "nobody is waiting" would be a guess
        val unknown = missing == PermissionGroup.CallLog || (onPeople && missing == PermissionGroup.Notifications)
        val hold = remember { PeopleHold() }

        // The result of the last choice, in place of the hint for a moment
        var said by remember { mutableStateOf<String?>(null) }
        var saidId by remember { mutableIntStateOf(0) }
        LaunchedEffect(saidId) {
            if (saidId > 0) {
                delay(SaidMillis)
                said = null
            }
        }
        fun say(text: String) {
            said = text
            saidId++
        }

        fun perform(action: PersonAction, person: MinimalPerson) {
            when (action) {
                PersonAction.Message -> vm.message(context, person)
                PersonAction.Call -> vm.call(context, person)
                PersonAction.VideoCall -> vm.videoCall(context, person)
                PersonAction.CallHistory -> vm.openCallHistory(context)
            }
            say(context.getString(action.label) + ", " + person.name)
        }

        // The rows follow a swipe between the tabs a little, and come in from the side of the new tab
        val slide = remember { Animatable(0f) }
        val slidePx = with(LocalDensity.current) { TabSlide.toPx() }
        fun switchTab(to: Int) {
            if (to == tab) return
            val from = if (to > tab) slidePx else -slidePx
            hold.close()
            said = null
            tab = to
            scope.launch {
                slide.snapTo(from)
                slide.animateTo(0f, out(MinimalMotion.SentenceMs))
            }
        }
        val tabSwipe = Modifier.tabSwipe(
            canSwipe = { left -> !hold.active && tab == if (left) 0 else 1 },
            onDrag = { dx -> scope.launch { slide.snapTo((dx * 0.4f).coerceIn(-slidePx, slidePx)) } },
            onEnd = { switch ->
                if (switch) switchTab(1 - tab)
                else scope.launch { slide.animateTo(0f, MinimalMotion.Snappy) }
            },
        )

        BackHandler(isActive && hold.active) { hold.close() }
        // Whatever the choices were for is gone when these change
        LaunchedEffect(people, calls, isActive, tab) { hold.close() }
        // Coming back from an app means going home, not back to this page
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            hold.close()
            if (isActive) scope.launch { state.reset() }
        }

        // Rows below the held one first, then above, as on home. There are always six places,
        // so that a name in a short list still has room for its four choices.
        val slots = remember(hold.held) {
            val result = arrayOfNulls<PersonAction>(PEOPLE_ROWS)
            if (hold.held >= 0) {
                val list = PersonAction.entries
                var k = 0
                for (r in hold.held + 1 until PEOPLE_ROWS) if (k < list.size) result[r] = list[k++]
                for (r in hold.held - 1 downTo 0) if (k < list.size) result[r] = list[k++]
            }
            result
        }

        Box(
            modifier
                .fillMaxSize()
                .minimalBackground(tone)
                .padding(insets)
                .padding(horizontal = EdgePadding)
                // Closes the choices on any press that no child handled.
                .pointerInput(hold.active) {
                    if (!hold.active) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown()
                        while (true) {
                            val change = awaitPointerEvent().changes.first()
                            change.consume()
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                        }
                        hold.close()
                    }
                }
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val pageWidth = maxWidth
                val chrome = TabHeight + HintGap + HintHeight + FooterHeight
                // The toggles go first on short screens, then the rows shrink
                val showToggles = maxHeight >= chrome + ToggleBand + PersonRowHeight * PEOPLE_ROWS + ReadableSentence
                val fixed = chrome + if (showToggles) ToggleBand else 0.dp
                val rowHeight = ((maxHeight - fixed - ReadableSentence) / PEOPLE_ROWS).coerceIn(MinRowHeight, PersonRowHeight)
                val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
                val nameSize = (if (onPeople) 36.sp else 32.sp) * (rowHeight / PersonRowHeight)

                Column(Modifier.fillMaxSize()) {
                    // Sentence
                    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)) {
                        Crossfade(
                            (if (onPeople) peopleBrief else callsBrief)
                                .takeUnless { brief -> unknown && brief.none { it.onTap != null } }.orEmpty(),
                            animationSpec = out(MinimalMotion.SentenceMs),
                            label = "brief",
                        ) { SentenceText(it, tone, mutedState) }
                    }

                    // Tabs
                    Row(Modifier.fillMaxWidth().then(tabSwipe), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        listOf(R.string.minimal_people, R.string.minimal_calls).forEachIndexed { i, name ->
                            val selected = tab == i
                            Box(
                                Modifier
                                    .height(TabHeight)
                                    .selectable(selected, role = Role.Tab) { switchTab(i) },
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    stringResource(name),
                                    style = TextStyle(
                                        fontFamily = MinimalFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = if (selected) FontWeight.W700 else FontWeight.W400,
                                        color = if (selected) tone.ink else tone.muted,
                                    ),
                                )
                            }
                        }
                    }

                    // Rows. The room is kept while loading and when empty, so that nothing below moves.
                    val currentRows by rememberUpdatedState(loaded.orEmpty())
                    val currentSlots by rememberUpdatedState(slots)
                    val currentRowPx by rememberUpdatedState(rowPx)
                    val holdable by rememberUpdatedState(onPeople)
                    val longClickLabel = stringResource(R.string.minimal_people_hint)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(rowHeight * PEOPLE_ROWS)
                            .then(tabSwipe)
                            .graphicsLayer {
                                translationX = slide.value
                                alpha = 1f - (abs(slide.value) / (TabSlide.toPx() * 2)).coerceAtMost(0.7f)
                            }
                            .pointerInput(Unit) {
                                val slop = viewConfiguration.touchSlop
                                fun rowAt(y: Float) = (y / currentRowPx).toInt().coerceIn(0, PEOPLE_ROWS - 1)

                                /** Finger released on [row] in hold mode. */
                                fun release(row: Int, sticky: Boolean) {
                                    val held = hold.held
                                    val person = currentRows.getOrNull(held)
                                    val action = currentSlots[row]
                                    when {
                                        person == null -> hold.close()
                                        action != null -> { perform(action, person); hold.close() }
                                        row == held && sticky -> { perform(PersonAction.Call, person); hold.close() }
                                        row == held -> hold.over = -1 // lifting on the name keeps the choices
                                        else -> hold.close()
                                    }
                                }

                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    val start = rowAt(down.position.y)
                                    val sticky = hold.active
                                    // Not ours: nothing here to press, so the scaffold gets the touch whole
                                    if (currentRows.isEmpty() || (!sticky && currentRows.getOrNull(start) == null)) {
                                        return@awaitEachGesture
                                    }
                                    // Keeps the scaffold's tap and long press out; its drag doesn't need an unconsumed down.
                                    down.consume()
                                    if (!sticky) {
                                        val person = currentRows[start]
                                        val canHold = holdable
                                        if (canHold) hold.pressed = start
                                        // 0 = pending, 1 = released, 2 = moved or taken over
                                        var result = 0
                                        var releasedAt = 0
                                        withTimeoutOrNull(if (canHold) HoldMillis else NoHold) {
                                            while (result == 0) {
                                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                                if (change == null || change.isConsumed ||
                                                    (change.position - down.position).getDistance() > slop
                                                ) result = 2
                                                else if (change.changedToUpIgnoreConsumed()) {
                                                    result = 1; releasedAt = rowAt(change.position.y)
                                                }
                                            }
                                        }
                                        hold.pressed = -1
                                        when (result) {
                                            1 -> {
                                                if (releasedAt == start) perform(PersonAction.Call, person)
                                                return@awaitEachGesture
                                            }
                                            2 -> return@awaitEachGesture
                                        }
                                        if (!canHold) return@awaitEachGesture
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        hold.held = start
                                    }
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
                                        if (change.changedToUpIgnoreConsumed()) break
                                        if (!change.pressed) break
                                    }
                                    if (hold.active) {
                                        if (change.changedToUpIgnoreConsumed()) release(row, sticky) else hold.close()
                                    }
                                }
                            }
                    ) {
                        if (loaded != null && loaded.isEmpty()) {
                            if (!unknown) Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.CenterStart) {
                                BasicText(
                                    stringResource(if (onPeople) R.string.minimal_people_empty else R.string.minimal_calls_empty),
                                    style = TextStyle(
                                        fontFamily = MinimalFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.W400,
                                        color = tone.muted,
                                    ),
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
                                        onClick {
                                            if (holding && action != null && heldPerson != null) perform(action, heldPerson)
                                            else if (person != null) perform(PersonAction.Call, person)
                                            hold.close()
                                            true
                                        }
                                        if (!holding && onPeople && person != null) onLongClick(longClickLabel) {
                                            hold.held = i; hold.over = i; true
                                        }
                                    }
                                }
                                HomeRow(
                                    rowModifier,
                                    person?.name.orEmpty(),
                                    person?.weight ?: FontWeight.W300,
                                    badge = null,
                                    slot = action?.let { stringResource(it.label) },
                                    holding = holding,
                                    isHeld = isHeld,
                                    toward = if (holding) (hold.held - i).let { if (it > 0) 1 else if (it < 0) -1 else 0 } else 0,
                                    distance = if (holding) abs(hold.held - i) else 0,
                                    pressed = hold.pressed == i,
                                    lit = hold.over == i && action != null,
                                    ink = tone.ink,
                                    fontSize = nameSize,
                                    height = rowHeight,
                                    trailing = if (person != null && !isHeld) personNote(person, tone.muted) else null,
                                )
                            }
                        }
                    }

                    // Hint, or the one way to get data that is missing. Both only take this line, so a
                    // missing permission never hides what is available.
                    val group = missing
                    val allow = group?.let {
                        when (it) {
                            PermissionGroup.CallLog -> R.string.minimal_allow_call_log
                            PermissionGroup.Contacts -> R.string.minimal_allow_contacts
                            PermissionGroup.Notifications -> R.string.minimal_allow_notifications
                            else -> null
                        }
                    }?.let { stringResource(it) }
                    val hint = said ?: when {
                        hold.active -> stringResource(R.string.minimal_people_hold_hint)
                        allow != null -> allow
                        else -> ""
                    }
                    Crossfade(
                        hint,
                        Modifier
                            .padding(top = HintGap)
                            .fillMaxWidth()
                            .height(HintHeight)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        animationSpec = out(MinimalMotion.LabelMs),
                        label = "hint",
                    ) { text ->
                        val asking = group != null && text == allow
                        Box(
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (asking) Modifier.clickable(role = Role.Button) {
                                        (context as? AppCompatActivity)?.let { vm.requestPermission(it, group!!) }
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            BasicText(
                                text,
                                style = TextStyle(
                                    fontFamily = MinimalFontFamily,
                                    fontSize = 17.sp,
                                    fontWeight = if (asking) FontWeight.W500 else FontWeight.W400,
                                    color = if (asking) tone.ink else tone.muted,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Quick toggles. The row is wider than the page by half the button padding each side,
                    // so the glyphs line up with the text above.
                    if (showToggles) {
                        val quick = buildList {
                            if (toggles.hasTorch) add(
                                Quick(
                                    R.string.minimal_flashlight, R.drawable.minimal_ic_flashlight, toggles.torchOn, Role.Switch,
                                    if (toggles.torchOn) R.string.minimal_flashlight_on else R.string.minimal_flashlight_off,
                                ) {
                                    toggles.toggleTorch()?.let {
                                        say(context.getString(if (it) R.string.minimal_flashlight_on else R.string.minimal_flashlight_off))
                                    }
                                }
                            )
                            add(
                                Quick(
                                    R.string.minimal_sound,
                                    if (toggles.soundOn) R.drawable.minimal_ic_sound else R.drawable.minimal_ic_vibrate,
                                    toggles.soundOn, Role.Switch,
                                    if (toggles.soundOn) R.string.minimal_sound_on else R.string.minimal_sound_vibrate,
                                ) {
                                    toggles.toggleSound()?.let {
                                        say(context.getString(if (it) R.string.minimal_sound_on else R.string.minimal_sound_vibrate))
                                    }
                                }
                            )
                            add(Quick(R.string.minimal_wifi, R.drawable.minimal_ic_wifi, toggles.wifiOn, Role.Button, null) {
                                toggles.openWifi(context)
                            })
                            add(Quick(R.string.minimal_bluetooth, R.drawable.minimal_ic_bluetooth, toggles.bluetoothOn, Role.Button, null) {
                                toggles.openBluetooth(context)
                            })
                        }
                        Row(
                            Modifier
                                .padding(top = 4.dp)
                                .height(56.dp)
                                .requiredWidth(pageWidth + 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (q in quick) QuickButton(q, tone)
                        }
                    }

                    // Footer
                    val label = TextStyle(fontFamily = MinimalFontFamily, fontSize = 17.sp, fontWeight = FontWeight.W500, color = tone.ink)
                    Row(Modifier.fillMaxWidth()) {
                        BottomLabel(
                            stringResource(if (onPeople) R.string.minimal_all_contacts else R.string.minimal_keypad),
                            label,
                            Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            hold.close()
                            if (onPeople) vm.openContacts(context) else vm.openKeypad(context)
                        }
                        BottomLabel(
                            stringResource(R.string.minimal_home),
                            label,
                            Modifier.widthIn(min = 72.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            hold.close()
                            scope.launch { state.navigateBack() }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Horizontal swipes between the tabs. Takes a drag only if [canSwipe] there (true for left), so that
 * the scaffold still gets the others: swiping left on the last tab goes home, as on the rest of the page.
 */
@Composable
private fun Modifier.tabSwipe(
    canSwipe: (left: Boolean) -> Boolean,
    onDrag: (dx: Float) -> Unit,
    onEnd: (switch: Boolean) -> Unit,
): Modifier {
    val can by rememberUpdatedState(canSwipe)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val velocity = VelocityTracker().apply { addPointerInputChange(down) }
            var left: Boolean? = null // the direction, once this is ours
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null || change.isConsumed) {
                    if (left != null) end(false)
                    break
                }
                velocity.addPointerInputChange(change)
                val moved = change.position - down.position
                if (left == null) {
                    if (!change.pressed) break
                    // Same distance as the scaffold's, which is asked after this
                    if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                    if (abs(moved.x) <= abs(moved.y) || !can(moved.x < 0)) break
                    left = moved.x < 0
                }
                change.consume()
                // Distance and speed towards the other tab
                val sign = if (left) -1 else 1
                val along = (moved.x * sign).coerceAtLeast(0f)
                if (!change.pressed) {
                    val speed = velocity.calculateVelocity().x * sign
                    end(along > 0f && speed > -TabSwipeSpeed.toPx() &&
                            (speed > TabSwipeSpeed.toPx() || along > TabSwipeDistance.toPx()))
                    break
                }
                drag(along * sign)
            }
        }
    }
}

/** The note and icon at the right end of a row, in the muted color. */
private fun personNote(person: MinimalPerson, muted: Color): @Composable RowScope.() -> Unit = {
    Row(
        Modifier.align(Alignment.CenterVertically).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            person.note,
            style = TextStyle(fontFamily = MinimalFontFamily, fontSize = 17.sp, fontWeight = FontWeight.W400, color = muted),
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
            contentDescription = null,
            modifier = Modifier.padding(start = 8.dp).size(18.dp),
            tint = muted,
        )
    }
}

/** A round 48 dp toggle, filled with ink while on. The glyph then takes the page's own color. */
@Composable
private fun QuickButton(quick: Quick, tone: MinimalTone) {
    val fill by animateColorAsState(if (quick.on) tone.ink else tone.ink.copy(alpha = 0f), out(150), label = "fill")
    val glyph by animateColorAsState(if (quick.on) tone.background else tone.ink, out(150), label = "glyph")
    val label = stringResource(quick.label)
    val state = quick.state?.let { stringResource(it) }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = quick.role, onClick = quick.onClick)
            .semantics {
                contentDescription = label
                if (state != null) stateDescription = state
                else toggleableState = if (quick.on) ToggleableState.On else ToggleableState.Off
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(quick.icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = glyph)
    }
}
