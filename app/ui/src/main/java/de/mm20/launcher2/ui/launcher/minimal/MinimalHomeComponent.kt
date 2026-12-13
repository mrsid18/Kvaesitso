package de.mm20.launcher2.ui.launcher.minimal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import de.mm20.launcher2.ui.component.weather.WeatherIcon
import de.mm20.launcher2.ui.component.weather.WeatherIconColors
import de.mm20.launcher2.ui.launcher.widgets.weather.weatherIconById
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
import de.mm20.launcher2.ui.launcher.minimal.MinimalMotion.out
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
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

private val RowHeight = 54.dp
internal const val HoldMillis = 350L

/** The least the sentence may get beside the strip below the apps. */
private val ReadableSentence = 96.dp
private const val SaidMillis = 1600L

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

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm: MinimalHomeVM = viewModel()
        viewModel<MinimalAppsVM>() // loads the app list before the first swipe
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val launcher = remember { MinimalLauncher() }

        val brief by vm.brief.collectAsStateWithLifecycle()
        val apps by vm.apps.collectAsStateWithLifecycle()
        val badges by vm.badges.collectAsStateWithLifecycle()
        val nowPlaying by vm.nowPlaying.collectAsStateWithLifecycle()
        val toggles = rememberMinimalToggles(isActive)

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
                reveal.animateTo(1f, out(MinimalMotion.RevealMs))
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
            loading = scope.launch { shortcuts = vm.shortcuts(app) }
        }
        BackHandler(held >= 0) { close() }
        LaunchedEffect(apps) { close() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { close() }

        // What a control just did, for a moment
        var said by remember { mutableStateOf<String?>(null) }
        var saidId by remember { mutableIntStateOf(0) }
        LaunchedEffect(saidId) {
            delay(SaidMillis)
            said = null
        }
        fun say(text: Int) {
            said = context.getString(text)
            saidId++
        }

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
                val listHeight = RowHeight * appList.size
                // The strip counts whether or not it shows something, so that the apps never move
                val showStrip = maxHeight >= listHeight + StripHeight + IconBarHeight + ReadableSentence
                Column(Modifier.fillMaxSize()) {
                    // Sentence
                    val sentenceBox = Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)
                    Box(sentenceBox) {
                        Crossfade(brief, animationSpec = out(MinimalMotion.SentenceMs), label = "brief") {
                            SentenceText(it, tone, mutedState)
                        }
                    }

                    val music = nowPlaying
                    val note = said ?: if (music?.playing == false) stringResource(R.string.minimal_paused) else null
                    val openPlayer = { close(); vm.openPlayer(context) }
                    val togglePause = { close(); vm.togglePause() }
                    val skipToNext = { close(); vm.skipToNext() }
                    // Without the strip there is no place for it below. It takes its room from the
                    // sentence, so the apps never move.
                    if (!showStrip) FadingMediaRow(music, note, vm.progress, ink, muted, openPlayer, togglePause, skipToNext)

                    // App list
                    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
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

                    val hintStyle = TextStyle(fontFamily = MinimalFontFamily, fontSize = 17.sp, color = muted)
                    if (showStrip) {
                        var lastMedia by remember { mutableStateOf(music) } // kept for the fade out
                        if (music != null) lastMedia = music
                        val strip = if (hint == null && music != null) Strip("", true) else Strip(hint ?: said.orEmpty(), false)
                        Crossfade(
                            strip,
                            Modifier
                                .fillMaxWidth()
                                .height(StripHeight)
                                .padding(top = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            animationSpec = out(MinimalMotion.LabelMs),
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
                        if (showStrip) null else hint ?: said.takeIf { music == null },
                        Modifier.fillMaxWidth().height(IconBarHeight),
                        animationSpec = out(MinimalMotion.LabelMs),
                        label = "bar",
                    ) { text ->
                        if (text != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            BasicText(text, style = hintStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else MinimalIconBar(
                            buildList {
                                add(BarItem(stringResource(R.string.minimal_search), MinimalIcons.Search) {
                                    close()
                                    scope.launch { state.onSearchBarTap() }
                                })
                                if (toggles.hasTorch) add(
                                    BarItem(stringResource(R.string.minimal_flashlight), MinimalIcons.Flashlight, on = toggles.torchOn) {
                                        close()
                                        toggles.toggleTorch()?.let {
                                            say(if (it) R.string.minimal_flashlight_on else R.string.minimal_flashlight_off)
                                        }
                                    }
                                )
                                add(BarItem(stringResource(R.string.minimal_quiet), MinimalIcons.Quiet, on = toggles.quietOn) {
                                    close()
                                    toggles.toggleQuiet(context)?.let {
                                        say(if (it) R.string.minimal_quiet_on else R.string.minimal_quiet_off)
                                    }
                                })
                                add(BarItem(stringResource(R.string.minimal_all_apps), MinimalIcons.AllApps) {
                                    close()
                                    scope.launch { state.openApps() }
                                })
                            },
                            tone,
                        )
                    }
                }
            }
        }
    }
}

private class RowMemo(var shortcut: String? = null, var from: Float = 0f)

/**
 * One row. The name and the choice that takes its place in hold mode ([slot]) are separate layers,
 * so each can fade on its own. Everything animated is read in graphicsLayer only. With [trailing],
 * the name takes the rest of the row, so that [trailing] ends at the edge and is never pushed off.
 * With [rest], which is drawn small after [label], a long [label] shrinks before it is cut off.
 */
@Composable
internal fun HomeRow(
    modifier: Modifier,
    label: String,
    fontWeight: FontWeight,
    badge: Int?,
    slot: String?,
    holding: Boolean,
    isHeld: Boolean,
    toward: Int,
    distance: Int,
    pressed: Boolean,
    lit: Boolean,
    ink: Color,
    fontSize: TextUnit = 36.sp,
    height: Dp = RowHeight,
    rest: String? = null,
    restColor: Color = ink,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val memo = remember { RowMemo() }
    slot?.let { memo.shortcut = it }
    if (toward != 0) memo.from = toward * with(density) { MinimalMotion.ShortcutSlide.toPx() }
    val nameHidden = holding && !isHeld
    val showShortcut = slot != null
    val delay = (distance * MinimalMotion.StaggerMs).coerceAtMost(MinimalMotion.MaxStaggerMs)

    val name = remember { Animatable(if (nameHidden) 0f else 1f) }
    val shortcut = remember { Animatable(if (showShortcut) 1f else 0f) }
    val press = remember { Animatable(1f) }
    val nudge by MinimalMotion.nudge(lit, with(density) { MinimalMotion.NudgeDistance.toPx() })

    LaunchedEffect(nameHidden) {
        name.animateTo(if (nameHidden) 0f else 1f, out(if (nameHidden) MinimalMotion.NamesOutMs else MinimalMotion.NamesInMs))
    }
    LaunchedEffect(showShortcut) {
        if (showShortcut) shortcut.animateTo(1f, out(MinimalMotion.ShortcutsInMs, delay))
        else shortcut.animateTo(0f, out(MinimalMotion.ShortcutsOutMs))
    }
    // Presses in at once and keeps building slowly, so the hold feels like it charges.
    LaunchedEffect(pressed) {
        if (pressed) {
            press.animateTo(MinimalMotion.PressScale, MinimalMotion.Snappy)
            press.animateTo(MinimalMotion.HoldScale, tween(HoldMillis.toInt(), easing = LinearEasing))
        } else press.animateTo(1f, MinimalMotion.Snappy)
    }

    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier
                .graphicsLayer {
                    alpha = name.value
                    scaleX = press.value
                    scaleY = press.value
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .then(if (nameHidden) Modifier.clearAndSetSemantics { } else Modifier),
        ) {
            Row(Modifier.weight(1f, fill = trailing != null)) {
                val weight = if (isHeld) FontWeight.W800 else fontWeight
                BasicText(
                    label,
                    modifier = Modifier.alignByBaseline(),
                    style = TextStyle(
                        fontFamily = MinimalFontFamily,
                        fontWeight = weight,
                        color = ink,
                        fontSize = fontSize,
                        letterSpacing = (-0.02).em,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = if (rest == null) null
                    else TextAutoSize.StepBased(minFontSize = fontSize * 0.6f, maxFontSize = fontSize, stepSize = 1.sp),
                )
                var cut by remember { mutableStateOf(false) }
                if (!rest.isNullOrEmpty()) BasicText(
                    rest,
                    onTextLayout = { cut = it.isLineEllipsized(0) },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .alignByBaseline()
                        // A letter or two and an ellipsis say nothing
                        .drawWithContent { if (!cut || size.width >= 48.dp.toPx()) drawContent() }
                        .padding(start = 8.dp),
                    style = TextStyle(fontFamily = MinimalFontFamily, fontSize = 20.sp, color = restColor),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            badge?.let { MinimalBadge(it, ink) }
            trailing?.invoke(this)
        }
        memo.shortcut?.let { choice ->
            BasicText(
                choice,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = shortcut.value
                        translationY = (1f - shortcut.value) * memo.from
                        translationX = nudge
                    }
                    .then(if (showShortcut) Modifier else Modifier.clearAndSetSemantics { }),
                style = TextStyle(
                    fontFamily = MinimalFontFamily,
                    fontWeight = if (lit) FontWeight.W700 else FontWeight.W300,
                    color = ink,
                    fontSize = 26.sp,
                    letterSpacing = (-0.02).em,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Kvaesitso's weather icon in the colors of [tone], as large as its place in the text. */
@Composable
private fun BriefWeatherIcon(icon: BriefIcon, tone: MinimalTone) {
    val colors = remember(tone) {
        fun cloud(fade: Float) = lerp(tone.muted, tone.background, fade)
        WeatherIconColors(
            sun = tone.ink, moon = tone.ink,
            cloud1 = cloud(0f), cloud2 = cloud(0.15f), cloud3 = cloud(0.3f), cloud4 = cloud(0.4f), cloud5 = cloud(0.55f),
            rain = tone.ink, snow = tone.ink, hail = tone.ink, fog = tone.muted, wind = tone.muted,
            lightningBolt = tone.ink, hot = tone.ink, cold = tone.ink,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        WeatherIcon(
            weatherIconById(icon.id),
            // Always draws at 24 dp
            Modifier.requiredSize(24.dp).scale(maxWidth / 24.dp),
            night = icon.night,
            colors = colors,
        )
    }
}

/** [muted] is read in the draw phase only, so the tone tween never rebuilds the text. */
@Composable
internal fun SentenceText(brief: List<BriefPart>, tone: MinimalTone, muted: State<Color>) {
    val context = LocalContext.current
    val linkInk = tone.ink
    val icons = remember(brief, tone) {
        brief.filter { it.icon != null }.associate { part ->
            val icon = part.icon!!
            val tap = part.onTap
            icon.toString() to InlineTextContent(Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // The text link beside it is the screen reader's stop, so not a second one
                        .clearAndSetSemantics { }
                        .then(
                            if (tap == null) Modifier else Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { tap(context) }
                        )
                ) { BriefWeatherIcon(icon, tone) }
            }
        }
    }
    val text = remember(brief, linkInk) {
        buildAnnotatedString {
            for (part in brief) {
                val tap = part.onTap
                if (part.icon != null) {
                    appendInlineContent(part.icon.toString(), " ")
                    append(Typography.nbsp) // keeps the icon on the line of the words it belongs to
                    continue
                }
                if (tap == null) append(part.text) else withLink(
                    LinkAnnotation.Clickable(
                        tag = part.text,
                        styles = TextLinkStyles(
                            SpanStyle(fontWeight = FontWeight.W600, color = linkInk, textDecoration = TextDecoration.None)
                        ),
                    ) { tap(context) }
                ) { append(part.text) }
            }
        }
    }
    BoxWithConstraints {
        // Auto size shrinks the text when there is less room, but doesn't grow it back when there is more
        key(constraints) {
            BasicText(
                text,
                style = TextStyle(
                    fontFamily = MinimalFontFamily,
                    fontWeight = FontWeight.W300,
                    lineHeight = (40 / 31f).em,
                    letterSpacing = (-0.015).em,
                ),
                color = { muted.value },
                overflow = TextOverflow.Clip,
                inlineContent = icons,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 31.sp, stepSize = 1.sp),
            )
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
        enter = fadeIn(out(MinimalMotion.LabelMs)),
        exit = fadeOut(out(MinimalMotion.LabelMs)),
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
                style = TextStyle(fontFamily = MinimalFontFamily, fontSize = 20.sp, letterSpacing = (-0.01).em, color = muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Moved out by the padding inside the button, so the last icon lines up with the edge
        Row(Modifier.offset(x = 12.dp)) {
            val label = stringResource(if (music.playing) R.string.music_widget_pause else R.string.music_widget_play)
            IconButton(onClick = onTogglePause, Modifier.semantics { contentDescription = label }) {
                LineIcon(if (music.playing) MinimalIcons.Pause else MinimalIcons.Play, ink, 2f)
            }
            val next = stringResource(R.string.music_widget_next_track)
            if (music.canSkip) IconButton(onClick = onNext, Modifier.semantics { contentDescription = next }) {
                LineIcon(MinimalIcons.Next, ink, 2f)
            }
        }
    }
}
