@file:OptIn(ExperimentalFoundationApi::class)

package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.roundToIntRect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.Text
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.minimal.MinimalMotion.out
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private val StripWidth = 100.dp
private val ListEndPadding = 84.dp
private val EdgePadding = 24.dp
private val ActiveCell = 60.dp
private val MinCell = 26.dp
private val ExclusionHeight = 200.dp // Android caps gesture exclusion at 200dp vertically

/**
 * All apps, grouped by initial letter. One finger can pick a letter on the right, slide left over
 * the apps of that letter and lift to open the one under it.
 */
internal object MinimalAppsComponent : ScaffoldComponent() {
    override val drawBackground = false
    override val showSearchBar = false
    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)
    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)

    override val darkSystemBarIcons: Boolean
        get() = !DayPart.at(LocalTime.now()).tone.isDark

    private val launcher = MinimalLauncher()
    private var lastLetter: String? = null

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm = viewModel<MinimalAppsVM>()
        val data by vm.groups.collectAsStateWithLifecycle()
        val tone = remember(isActive) { DayPart.at(LocalTime.now()).tone }
        val scope = rememberCoroutineScope()

        // Coming back from an app means going home, not back to this list
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (isActive) scope.launch { state.reset() }
        }

        Column(
            modifier
                .fillMaxSize()
                .background(tone.background)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                data?.takeIf { it.count > 0 }?.let { Content(it, tone) }
            }
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(start = EdgePadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = data?.let { pluralStringResource(R.plurals.minimal_app_count, it.count, it.count) } ?: "",
                    modifier = Modifier.weight(1f),
                    color = tone.muted,
                    style = style(16.sp, FontWeight.W400),
                )
                Box(
                    Modifier
                        .fillMaxHeight()
                        .clickable(role = Role.Button) { scope.launch { state.navigateBack() } }
                        .padding(horizontal = EdgePadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.minimal_home), color = tone.ink, style = style(18.sp, FontWeight.W500))
                }
            }
        }
    }

    @Composable
    private fun Content(data: AppGroups, tone: MinimalTone) {
        val density = LocalDensity.current
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current

        var height by remember { mutableIntStateOf(0) }
        val box = remember { FloatArray(3) } // window x, y and width of this box
        var activeLetter by remember { mutableStateOf(lastLetter) }
        var over by remember { mutableIntStateOf(-1) }

        val count = data.letters.size
        val active = data.letters.indexOf(activeLetter).takeIf { it >= 0 } ?: (count / 2)
        val entries = data.groups[active]

        // Lens shapes for every possible active letter, so the gliding lens only interpolates.
        val shapes = remember(count, height) {
            Array(count) {
                lensTops(
                    count, it, height.toFloat(),
                    with(density) { ActiveCell.toPx() }, with(density) { MinCell.toPx() },
                )
            }
        }
        val tops = shapes[active]
        val rowPx = with(density) { rowHeight(entries.size, height.toFloat(), 54.dp.toPx(), 36.dp.toPx()) }
        val top = listTop(entries.size, rowPx, (tops[active] + tops[active + 1]) / 2, height.toFloat())
        val scroll = key(activeLetter) { rememberScrollState() }

        val currentScroll by rememberUpdatedState(scroll)

        // The lens centre as a fractional letter index. Only visuals follow it, the finger mapping
        // and haptics use the integer letter.
        val lens = remember { Animatable(active.toFloat()) }
        LaunchedEffect(active) { lens.animateTo(active.toFloat(), MinimalMotion.Snappy) }

        // App names of a newly picked letter fade in from a little to the right. A scrub restarts
        // from a dim start instead of from zero, which keeps it from flickering.
        val reveal = remember { Animatable(1f) }
        val shownLetter = remember { arrayOf(activeLetter) }
        LaunchedEffect(activeLetter) {
            if (shownLetter[0] == activeLetter) return@LaunchedEffect
            shownLetter[0] = activeLetter
            reveal.snapTo(minOf(reveal.value, 0.35f))
            reveal.animateTo(1f, out(MinimalMotion.LetterMs))
        }
        val latest = rememberUpdatedState(Triple(data, entries, floatArrayOf(top, rowPx)))

        LaunchedEffect(scroll) {
            snapshotFlow { scroll.value == 0 }.collect { isAtTop.value = it }
        }

        fun open(entry: AppEntry, bounds: IntRect?) {
            launcher.launch(context, entry.app, bounds)
        }

        Box(
            Modifier.fillMaxSize().onGloballyPositioned {
                height = it.size.height
                val p = it.positionInWindow()
                box[0] = p.x
                box[1] = p.y
                box[2] = it.size.width.toFloat()
            }
        ) {
            val slidePx = with(density) { 10.dp.toPx() }
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = reveal.value
                        translationX = (1f - reveal.value) * slidePx
                    }
                    .verticalScroll(scroll)
            ) {
                Box(Modifier.height(with(density) { top.toDp() }))
                val rowDp = with(density) { rowPx.toDp() }
                entries.forEachIndexed { i, entry ->
                    AppRow(
                        entry = entry,
                        height = rowDp,
                        scale = rowPx / with(density) { 54.dp.toPx() },
                        selected = i == over,
                        tone = tone,
                        onClick = { bounds -> open(entry, bounds) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            entry.app.openAppDetails(context)
                        },
                    )
                }
            }

            // The strip owns the whole gesture once a finger lands on it, also while the finger
            // slides left over the list (pointer events keep going to the node that got the down).
            val centerPx = (tops[active] + tops[active + 1]) / 2
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(StripWidth)
                    .fillMaxHeight()
                    .systemGestureExclusion { c ->
                        val h = with(density) { ExclusionHeight.toPx() }
                        val t = (centerPx - h / 2).coerceIn(0f, (c.size.height - h).coerceAtLeast(0f))
                        Rect(0f, t, c.size.width.toFloat(), t + h)
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            try {
                                var change = down
                                while (true) {
                                    // The system took the gesture over, e.g. for back. This isn't a lift.
                                    if (!change.pressed && change.isConsumed) break
                                    change.consume()
                                    val scroll = currentScroll
                                    val (d, list, geo) = latest.value
                                    val pos = change.position
                                    val h = size.height.toFloat()
                                    if (pos.x >= 0f) {
                                        over = -1
                                        val i = letterAt(pos.y, h, d.letters.size)
                                        if (i >= 0 && d.letters[i] != activeLetter) {
                                            activeLetter = d.letters[i]
                                            lastLetter = activeLetter
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                        }
                                    } else {
                                        val max = scroll.maxValue.toFloat()
                                        if (max > 0f) {
                                            scroll.dispatchRawDelta(slideScroll(pos.y, h, max) - scroll.value)
                                        }
                                        val i = rowAt(pos.y, scroll.value.toFloat(), geo[0], geo[1], list.size)
                                        if (i != over) {
                                            over = i
                                            if (i >= 0) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                        }
                                    }
                                    if (!change.pressed) {
                                        val i = over
                                        if (i in list.indices) {
                                            val left = box[0] + EdgePadding.toPx()
                                            val y = box[1] + geo[0] + i * geo[1] - scroll.value
                                            val width = box[2] - EdgePadding.toPx() - ListEndPadding.toPx()
                                            open(list[i], Rect(left, y, left + width, y + geo[1]).roundToIntRect())
                                        }
                                        break
                                    }
                                    val event = awaitPointerEvent()
                                    change = event.changes.firstOrNull { it.id == down.id } ?: break
                                }
                            } finally {
                                over = -1
                            }
                        }
                    }
            ) {
                Letters(data.letters, active, shapes, lens, height.toFloat(), tone) {
                    activeLetter = data.letters[it]
                    lastLetter = activeLetter
                }
            }
        }
    }
}

private fun style(size: TextUnit, weight: FontWeight) = TextStyle(
    fontFamily = MinimalFontFamily,
    fontSize = size,
    fontWeight = weight,
    lineHeight = size,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

@Composable
private fun AppRow(
    entry: AppEntry,
    height: Dp,
    scale: Float,
    selected: Boolean,
    tone: MinimalTone,
    onClick: (IntRect?) -> Unit,
    onLongClick: () -> Unit,
) {
    val bounds = remember { arrayOfNulls<IntRect>(1) }
    val nudge by MinimalMotion.nudge(selected, with(LocalDensity.current) { MinimalMotion.NudgeDistance.toPx() })
    val workSuffix = stringResource(R.string.minimal_work_suffix)
    val text = remember(entry, scale, tone, workSuffix) {
        buildAnnotatedString {
            append(entry.label)
            if (entry.isWork) {
                withStyle(SpanStyle(color = tone.muted, fontSize = 15.sp * scale, fontWeight = FontWeight.W400)) {
                    append(" $workSuffix")
                }
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { bounds[0] = it.boundsInWindow().roundToIntRect() }
            .combinedClickable(role = Role.Button, onLongClick = onLongClick) { onClick(bounds[0]) }
            .padding(start = EdgePadding, end = ListEndPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            modifier = Modifier.graphicsLayer { translationX = nudge },
            color = tone.ink,
            style = style(34.sp * scale, if (selected) FontWeight.W800 else FontWeight.W300),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The letter strip. Every letter is measured once at the largest size; its cell and size follow
 * the gliding [lens] in the draw phase only, by translating and scaling its layer.
 */
@Composable
private fun Letters(
    letters: List<String>,
    active: Int,
    shapes: Array<FloatArray>,
    lens: Animatable<Float, *>,
    height: Float,
    tone: MinimalTone,
    onSelect: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val endPad = with(density) { 20.dp.toPx() }
    val cellPx = with(density) { ActiveCell.roundToPx() }
    val count = letters.size
    Layout(
        content = {
            letters.forEachIndexed { i, letter ->
                val distance = abs(i - active)
                val description = stringResource(R.string.minimal_apps_under, letter)
                Box(
                    Modifier
                        .graphicsLayer {
                            val a = lens.value.coerceIn(0f, (shapes.size - 1).coerceAtLeast(0).toFloat())
                            val k = floor(a).toInt()
                            val f = a - k
                            val lo = shapes[k]
                            val hi = shapes[minOf(k + 1, shapes.size - 1)]
                            val top = lo[i] + (hi[i] - lo[i]) * f
                            val bottom = lo[i + 1] + (hi[i + 1] - lo[i + 1]) * f
                            val near = (1f - abs(i - a)).coerceAtLeast(0f)
                            val small = lensTextSize((bottom - top) / density.density, false)
                            val sz = small + (lensTextSize(0f, true) - small) * near
                            translationY = (top + bottom) / 2 - cellPx / 2f - (i * height / count).roundToInt()
                            scaleX = sz / lensTextSize(0f, true)
                            scaleY = scaleX
                            transformOrigin = TransformOrigin((this.size.width - endPad) / this.size.width, 0.5f)
                        }
                        .focusable()
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = description
                            onClick { onSelect(i); true }
                        }
                        .padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = letter,
                        color = if (distance < 3) tone.ink else tone.muted,
                        style = style(
                            lensTextSize(0f, true).sp,
                            when {
                                i == active -> FontWeight.W800
                                distance == 1 -> FontWeight.W500
                                else -> FontWeight.W400
                            },
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        layout(constraints.maxWidth, constraints.maxHeight) {
            measurables.forEachIndexed { i, m ->
                m.measure(Constraints.fixed(constraints.maxWidth, cellPx))
                    .place(0, (i * height / count).roundToInt())
            }
        }
    }
}
