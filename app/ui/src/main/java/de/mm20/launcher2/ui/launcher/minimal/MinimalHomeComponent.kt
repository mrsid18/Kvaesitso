package de.mm20.launcher2.ui.launcher.minimal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.preferences.MinimalBackground
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.BarItem
import de.mm20.launcher2.ui.launcher.pages.HoldMillis
import de.mm20.launcher2.ui.launcher.pages.HomeRow
import de.mm20.launcher2.ui.launcher.pages.HomeRowHeight
import de.mm20.launcher2.ui.launcher.pages.IconBarHeight
import de.mm20.launcher2.ui.launcher.pages.LineIcon
import de.mm20.launcher2.ui.launcher.pages.PageFontFamily
import de.mm20.launcher2.ui.launcher.pages.PageIconBar
import de.mm20.launcher2.ui.launcher.pages.PageIcons
import de.mm20.launcher2.ui.launcher.pages.PageLauncher
import de.mm20.launcher2.ui.launcher.pages.PageMotion
import de.mm20.launcher2.ui.launcher.pages.PageMotion.out
import de.mm20.launcher2.ui.launcher.pages.SentenceText
import de.mm20.launcher2.ui.launcher.pages.StripHeight
import de.mm20.launcher2.ui.launcher.pages.apps.AppsVM
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.today.DayPart
import de.mm20.launcher2.ui.launcher.today.rememberBrief
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.math.sign

/** First appearance only, kept for the process so coming back from an app never replays it. */
internal var minimalIntroPlayed = false

/** The least the sentence may get beside the strip below the apps. */
private val ReadableSentence = 96.dp

/** What the strip between the apps and the icons shows: [text], or the media row. */
private data class Strip(val text: String, val media: Boolean)

internal object MinimalHomeComponent : ScaffoldComponent() {

    override val drawBackground: Boolean = false
    override val showSearchBar: Boolean = false

    override var isAtTop: State<Boolean?> = mutableStateOf(true)
    override var isAtBottom: State<Boolean?> = mutableStateOf(true)

    override val darkSystemBarIcons: Boolean
        get() = !MinimalThemes.tone.isDark
    override val backdrop: Modifier get() = MinimalThemes.backdrop
    override val showsWallpaper: Boolean
        get() = MinimalThemes.current.background == MinimalBackground.Wallpaper

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm: MinimalHomeVM = viewModel()
        viewModel<AppsVM>() // loads the app list before the first swipe
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val launcher = remember { PageLauncher() }

        val brief = rememberBrief()
        val apps by vm.apps.collectAsStateWithLifecycle()
        val badges by vm.badges.collectAsStateWithLifecycle()
        val nowPlaying by vm.nowPlaying.collectAsStateWithLifecycle()

        // Time
        var now by remember { mutableStateOf(ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES)) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    val t = ZonedDateTime.now()
                    now = t.truncatedTo(ChronoUnit.MINUTES)
                    delay(60_000L - (t.second * 1000L + t.nano / 1_000_000) % 60_000L)
                }
            }
        }
        LaunchedEffect(now) { vm.setTime(now) }

        val part = DayPart.at(now.toLocalTime())
        val tone = MinimalThemes.current.tone(part)
        SideEffect { MinimalThemes.part = part }
        val ink by animateColorAsState(tone.ink, out(300))
        val mutedState = animateColorAsState(tone.muted, out(300))
        val muted by mutedState

        // Content fades in once when the first data arrives, never again on returning from an app.
        val reveal = remember { Animatable(if (minimalIntroPlayed) 1f else 0f) }
        val appsNow by rememberUpdatedState(apps)
        LaunchedEffect(Unit) {
            if (reveal.value < 1f) {
                withTimeoutOrNull(500) { snapshotFlow { appsNow != null }.first { it } }
                minimalIntroPlayed = true
                reveal.animateTo(1f, out(PageMotion.RevealMs))
            }
        }

        // Hold state
        var held by remember { mutableIntStateOf(-1) }
        var over by remember { mutableIntStateOf(-1) }
        var pressed by remember { mutableIntStateOf(-1) } // row under a finger that may still become a hold
        var shortcuts by remember { mutableStateOf<List<AppShortcut>?>(null) }
        var loading by remember { mutableStateOf<Job?>(null) }
        val appList = apps.orEmpty()
        val slots = remember(held, shortcuts, appList.size) {
            val result = arrayOfNulls<AppShortcut>(appList.size)
            val list = shortcuts
            if (held >= 0 && list != null) {
                var k = 0
                for (r in held + 1 until result.size) if (k < list.size) result[r] = list[k++]
                for (r in held - 1 downTo 0) if (k < list.size) result[r] = list[k++]
            }
            result
        }
        fun close() {
            loading?.cancel(); loading = null
            held = -1; over = -1; shortcuts = null
        }
        fun load(index: Int) {
            loading?.cancel()
            shortcuts = null
            val app = apps?.getOrNull(index) ?: return
            loading = scope.launch { shortcuts = launcher.shortcuts(app.app) }
        }
        BackHandler(held >= 0) { close() }
        LaunchedEffect(apps) { close() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { close() }

        val heldApp = appList.getOrNull(held)
        val hint = when {
            heldApp == null -> null
            shortcuts?.isEmpty() == true -> stringResource(R.string.minimal_no_shortcuts, heldApp.label)
            else -> stringResource(R.string.minimal_slide_to_shortcut)
        }

        Box(
            modifier
                .padding(insets)
                .padding(horizontal = 28.dp)
                // Closes held mode on any press that no child handled.
                .pointerInput(held >= 0) {
                    if (held < 0) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown()
                        while (true) {
                            val change = awaitPointerEvent().changes.first()
                            change.consume()
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                        }
                        close()
                    }
                }
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }) {
                val listHeight = HomeRowHeight * appList.size
                // The strip counts whether or not it shows something, so that the apps never move
                val showStrip = maxHeight >= listHeight + StripHeight + IconBarHeight + ReadableSentence
                Column(Modifier.fillMaxSize()) {
                    // Sentence
                    val sentenceBox = Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)
                    Box(sentenceBox) {
                        Crossfade(brief, animationSpec = out(PageMotion.SentenceMs), label = "brief") {
                            SentenceText(it, tone, mutedState)
                        }
                    }

                    val music = nowPlaying
                    val note = if (music?.playing == false) stringResource(R.string.minimal_paused) else null
                    val openPlayer = { close(); vm.openPlayer(context) }
                    val togglePause = { close(); vm.togglePause() }
                    val skipToNext = { close(); vm.skipToNext() }
                    // Without the strip there is no place for it below. It takes its room from the
                    // sentence, so the apps never move.
                    if (!showStrip) FadingMediaRow(music, note, vm.progress, ink, muted, openPlayer, togglePause, skipToNext)

                    // App list
                    val rowPx = with(LocalDensity.current) { HomeRowHeight.toPx() }
                    var origin by remember { mutableStateOf(Offset.Zero) }
                    val currentApps by rememberUpdatedState(appList)
                    val currentSlots by rememberUpdatedState(slots)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { origin = it.positionInWindow() }
                            .pointerInput(Unit) {
                                val slop = viewConfiguration.touchSlop
                                fun rowAt(y: Float) =
                                    (y / rowPx).toInt().coerceIn(0, (currentApps.size - 1).coerceAtLeast(0))

                                fun open(item: SavableSearchable, row: Int) {
                                    val x = origin.x.roundToInt()
                                    val y = (origin.y + row * rowPx).roundToInt()
                                    launcher.launch(context, item, IntRect(IntOffset(x, y), IntSize(size.width, rowPx.roundToInt())))
                                }

                                /** Finger released on [row] in held mode. */
                                fun release(row: Int, sticky: Boolean) {
                                    val shortcut = currentSlots.getOrNull(row)
                                    when {
                                        shortcut != null -> { open(shortcut, row); close() }
                                        row == held && sticky -> {
                                            currentApps.getOrNull(row)?.let { open(it.app, row) }
                                            close()
                                        }
                                        row == held && shortcuts?.isEmpty() != true -> over = -1
                                        else -> close()
                                    }
                                }

                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    // Keeps the scaffold's tap and long press out; its drag doesn't need an unconsumed down.
                                    down.consume()
                                    val start = rowAt(down.position.y)
                                    if (currentApps.isEmpty()) return@awaitEachGesture
                                    val sticky = held >= 0
                                    if (!sticky) load(start)
                                    if (!sticky) {
                                        pressed = start
                                        // 0 = pending, 1 = released, 2 = moved or taken over
                                        var result = 0
                                        var releasedAt = 0
                                        withTimeoutOrNull(HoldMillis) {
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
                                        pressed = -1
                                        when (result) {
                                            1 -> {
                                                loading?.cancel(); shortcuts = null
                                                if (releasedAt == start) open(currentApps[start].app, start)
                                                return@awaitEachGesture
                                            }
                                            2 -> { loading?.cancel(); shortcuts = null; return@awaitEachGesture }
                                        }
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        held = start
                                    }
                                    over = start
                                    var row = start
                                    var change: PointerInputChange = down
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        // The system took the gesture over, e.g. for back. This isn't a lift.
                                        if (!change.pressed && change.isConsumed) {
                                            close()
                                            break
                                        }
                                        change.consume()
                                        row = rowAt(change.position.y)
                                        if (row != over && !change.changedToUpIgnoreConsumed()) {
                                            over = row
                                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        if (change.changedToUpIgnoreConsumed()) break
                                        if (!change.pressed) break
                                    }
                                    if (held >= 0) {
                                        if (change.changedToUpIgnoreConsumed()) release(row, sticky) else close()
                                    }
                                }
                            }
                    ) {
                        val showShortcuts = stringResource(R.string.minimal_show_shortcuts)
                        for ((i, app) in appList.withIndex()) {
                            val slot = slots.getOrNull(i)
                            val isHeld = held == i
                            val holding = held >= 0
                            val rowModifier = when {
                                holding && !isHeld && slot == null -> Modifier.clearAndSetSemantics { }
                                else -> Modifier.semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    onClick {
                                        launcher.launch(context, slot ?: app.app); close(); true
                                    }
                                    if (!holding) onLongClick(showShortcuts) {
                                        load(i); held = i; true
                                    }
                                }
                            }
                            HomeRow(
                                rowModifier, app.label, app.weight, badges[app.app.key], slot?.label, holding, isHeld,
                                toward = if (holding) (held - i).sign else 0,
                                distance = if (holding) kotlin.math.abs(held - i) else 0,
                                pressed = pressed == i,
                                lit = over == i && slot != null,
                                ink = ink,
                            )
                        }
                    }

                    val hintStyle = TextStyle(fontFamily = PageFontFamily, fontSize = 17.sp, color = muted)
                    if (showStrip) {
                        var lastMedia by remember { mutableStateOf(music) } // kept for the fade out
                        if (music != null) lastMedia = music
                        val strip = if (hint == null && music != null) Strip("", true) else Strip(hint.orEmpty(), false)
                        Crossfade(
                            strip,
                            Modifier
                                .fillMaxWidth()
                                .height(StripHeight)
                                .padding(top = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            animationSpec = out(PageMotion.LabelMs),
                            label = "strip",
                        ) { shown ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                if (shown.media) lastMedia?.let {
                                    MediaRow(it, note, vm.progress, ink, muted, openPlayer, togglePause, skipToNext)
                                } else BasicText(shown.text, style = hintStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    // Where there is no strip, what it would say takes the place of the icons.
                    Crossfade(
                        if (showStrip) null else hint,
                        Modifier.fillMaxWidth().height(IconBarHeight),
                        animationSpec = out(PageMotion.LabelMs),
                        label = "bar",
                    ) { text ->
                        if (text != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            BasicText(text, style = hintStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else PageIconBar(
                            listOf(
                                BarItem(stringResource(R.string.minimal_search), PageIcons.Search) {
                                    close()
                                    scope.launch { state.onSearchBarTap() }
                                },
                                BarItem(stringResource(R.string.minimal_all_apps), PageIcons.AllApps) {
                                    close()
                                    scope.launch { state.openApps() }
                                },
                            ),
                            tone,
                        )
                    }
                }
            }
        }
    }
}

/** [MediaRow] that takes no room when [music] is null. */
@Composable
private fun FadingMediaRow(
    music: NowPlaying?,
    note: String?,
    progress: StateFlow<Float?>,
    ink: Color,
    muted: Color,
    onOpen: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
) {
    // Kept for the fade out
    var last by remember { mutableStateOf(music) }
    if (music != null) last = music
    AnimatedVisibility(
        music != null,
        enter = fadeIn(out(PageMotion.LabelMs)),
        exit = fadeOut(out(PageMotion.LabelMs)),
    ) {
        last?.let { MediaRow(it, note, progress, ink, muted, onOpen, onTogglePause, onNext) }
    }
}

/** What is playing, with its controls and how far it is. [note] is small text after the title. */
@Composable
private fun MediaRow(
    music: NowPlaying,
    note: String?,
    progress: StateFlow<Float?>,
    ink: Color,
    muted: Color,
    onOpen: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
) {
    val done = progress.collectAsStateWithLifecycle()
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .drawBehind {
                val played = done.value ?: return@drawBehind // radio and the like have no end
                val line = 2.dp.toPx()
                val top = Offset(0f, size.height - line)
                drawRect(ink.copy(alpha = 0.25f), top, Size(size.width, line))
                drawRect(ink, top, Size(size.width * played, line))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).height(48.dp).clickable(role = Role.Button, onClick = onOpen),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = ink, fontWeight = FontWeight.W600)) { append(music.title) }
                    if (note != null) append("  " + note)
                },
                style = TextStyle(fontFamily = PageFontFamily, fontSize = 20.sp, letterSpacing = (-0.01).em, color = muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Moved out by the padding inside the button, so the last icon lines up with the edge
        Row(Modifier.offset(x = 12.dp)) {
            val label = stringResource(if (music.playing) R.string.music_widget_pause else R.string.music_widget_play)
            IconButton(onClick = onTogglePause, Modifier.semantics { contentDescription = label }) {
                LineIcon(if (music.playing) PageIcons.Pause else PageIcons.Play, ink, 2f)
            }
            val next = stringResource(R.string.music_widget_next_track)
            if (music.canSkip) IconButton(onClick = onNext, Modifier.semantics { contentDescription = next }) {
                LineIcon(PageIcons.Next, ink, 2f)
            }
        }
    }
}
