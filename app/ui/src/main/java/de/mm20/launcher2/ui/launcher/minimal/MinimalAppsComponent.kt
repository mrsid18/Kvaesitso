@file:OptIn(ExperimentalFoundationApi::class)

package de.mm20.launcher2.ui.launcher.minimal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.SavableSearchable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private val StripWidth = 56.dp
private val LettersHeight = 440.dp // at the bottom, so a thumb reaches every letter
private val ListEndPadding = StripWidth + MinimalMotion.NudgeDistance
private val EdgePadding = 28.dp
private val ActiveCell = 60.dp
private val MinCell = 26.dp
private val RowHeight = 46.dp
private val EdgeZone = 64.dp // near the top and bottom, where a sliding finger pulls the list along
private val EdgeSpeed = 1100.dp // per second, at the very edge
private val ExclusionHeight = 200.dp // Android caps gesture exclusion at 200dp vertically

/**
 * All apps in one scrolling list. The letters on the right follow the list. One finger can also pick
 * a letter there to jump to it, slide left over the apps and lift to open the one under it.
 */
internal open class MinimalAppsComponent : ScaffoldComponent() {
    /** The colors of the page. Open so that another layout can dress this page in its own. */
    protected open val pageTone: MinimalTone
        get() = MinimalThemes.tone

    override val drawBackground = false
    override val showSearchBar = false
    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)
    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)

    override val darkSystemBarIcons: Boolean
        get() = !pageTone.isDark

    override val backdrop: Modifier get() = MinimalThemes.backdrop

    private val launcher = MinimalLauncher()

    private val fieldState = TextFieldState()
    private var blurTick by mutableIntStateOf(0)

    /** Takes the keyboard away while the page still slides out */
    override fun onPreDismiss(state: LauncherScaffoldState) {
        blurTick++
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
        fieldState.clearText()
    }

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm = viewModel<MinimalAppsVM>()
        val homeVm = viewModel<MinimalHomeVM>() // for the shortcuts of a held app
        val data by vm.groups.collectAsStateWithLifecycle()
        val tone = pageTone
        val scope = rememberCoroutineScope()

        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        var focused by remember { mutableStateOf(false) }
        val query = fieldState.text.toString()
        val searching = focused || query.isNotEmpty()
        val results = remember(query, data) { if (query.isBlank() || data == null) null else vm.search(query) }
        val launchOnEnter by vm.launchOnEnter.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val favorites: FavoritesService = koinInject()
        val navigationScope = LocalLifecycleOwner.current.lifecycleScope
        var hidden by remember { mutableStateOf<HiddenApp?>(null) }
        LaunchedEffect(hidden, isActive) {
            if (hidden != null && isActive) delay(5000)
            hidden = null
        }

        fun searchEverything(text: String) {
            MinimalSearchComponent.startText = text
            // Opening search dismisses this page first.
            navigationScope.launch { state.onSearchBarTap() }
        }

        val hold = remember {
            AppHold(
                scope,
                load = { e ->
                    val app = e.app
                    val shortcuts = homeVm.shortcuts(MinimalApp(app, e.label, FontWeight.W300))
                    val pinned = favorites.isPinned(app).first()
                    val actions = buildList {
                        if (pinned) add(HoldAction(R.string.minimal_apps_unpin) { favorites.unpinItem(app) })
                        else add(HoldAction(R.string.minimal_apps_pin) { favorites.pinItem(app) })
                        add(HoldAction(R.string.minimal_apps_hide) {
                            scope.launch {
                                val previous = favorites.getVisibility(app).first()
                                favorites.setVisibility(app, VisibilityLevel.Hidden)
                                // Wait for the asynchronous write before offering Undo.
                                favorites.getVisibility(app).first { it == VisibilityLevel.Hidden }
                                hidden = HiddenApp(e, previous)
                            }
                        })
                        if (app.canUninstall) add(HoldAction(R.string.menu_uninstall) { app.uninstall(context) })
                        add(HoldAction(R.string.menu_app_info) { app.openAppDetails(context) })
                    }
                    HoldMenu(shortcuts, actions)
                },
                open = { item, bounds -> launcher.launch(context, item, bounds) },
            )
        }

        fun endSearch() {
            fieldState.clearText()
            focusManager.clearFocus()
            keyboard?.hide()
        }
        BackHandler(isActive && searching) { endSearch() }
        // Declared after the one above, so it is asked first
        BackHandler(isActive && hold.active) { hold.close() }
        // Whatever the menu was for is gone when these change
        LaunchedEffect(query, data, isActive) { hold.close() }
        LaunchedEffect(blurTick) {
            if (blurTick > 0) {
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }

        // Coming back from an app means going home, not back to this list
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            hold.close()
            if (isActive) scope.launch { state.reset() }
        }

        Column(
            modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)
                )
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { hold.setArea(it) }) {
                // The names fade out under the menu, at once back in when it closes
                val names = remember(hold.entry) { Animatable(1f) }
                LaunchedEffect(hold.entry) {
                    if (hold.active) names.animateTo(0f, MinimalMotion.out(MinimalMotion.NamesOutMs))
                }
                // Hidden from screen readers while the menu covers it
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = names.value }
                        .then(if (hold.active) Modifier.clearAndSetSemantics { } else Modifier)
                ) {
                    if (results != null) Results(results, query, launchOnEnter, tone, vm, hold, ::searchEverything)
                    else data?.takeIf { it.count > 0 }
                        ?.let { Content(it, tone, vm, hold, showLetters = !searching && !hold.active) }
                }
                if (hold.active) HoldOverlay(hold, tone)
            }
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(start = EdgePadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val hint = data?.let { pluralStringResource(R.plurals.minimal_apps_search, it.count, it.count) } ?: ""
                BasicTextField(
                    state = fieldState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = hint },
                    textStyle = style(18.sp, FontWeight.W500).copy(color = tone.ink),
                    cursorBrush = SolidColor(tone.ink),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                    onKeyboardAction = {
                        // Searches again, the list on screen may be one key behind
                        val text = fieldState.text.toString()
                        val best = text.takeIf { it.isNotBlank() }?.let { vm.search(it).firstOrNull() }
                        keyboard?.hide()
                        if (best != null && launchOnEnter) launcher.launch(context, best.app)
                        else if (best == null && text.isNotBlank() && vm.groups.value != null) searchEverything(text)
                    },
                    decorator = { field ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painterResource(R.drawable.search_24px),
                                contentDescription = null,
                                modifier = Modifier.padding(end = 10.dp).size(22.dp),
                                tint = tone.muted,
                            )
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text(
                                    hint,
                                    modifier = Modifier.clearAndSetSemantics { },
                                    color = tone.muted,
                                    style = style(16.sp, FontWeight.W400),
                                    maxLines = 1,
                                )
                                field()
                            }
                        }
                    },
                )
                Box(
                    Modifier
                        .fillMaxHeight()
                        .clickable(role = Role.Button) {
                            if (searching) endSearch() else scope.launch { state.navigateBack() }
                        }
                        .padding(horizontal = EdgePadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (searching) android.R.string.cancel else R.string.minimal_home),
                        color = tone.ink,
                        style = style(18.sp, FontWeight.W500),
                    )
                }
            }
            hidden?.let { item ->
                Row(
                    Modifier.fillMaxWidth().height(48.dp).padding(start = EdgePadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.minimal_apps_hidden, item.entry.label),
                        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        color = tone.ink,
                        style = style(18.sp, FontWeight.W400),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.action_undo),
                        modifier = Modifier.clickable(role = Role.Button) {
                            // Visibility writes preserve the original pin position.
                            favorites.setVisibility(item.entry.app, item.previous)
                            hidden = null
                        }.padding(horizontal = EdgePadding, vertical = 14.dp),
                        color = tone.ink,
                        style = style(18.sp, FontWeight.W700),
                    )
                }
            }
        }
    }

    /** Matches for [query], best first. The one Enter opens is set bold. */
    @Composable
    private fun Results(
        results: List<AppEntry>,
        query: String,
        launchOnEnter: Boolean,
        tone: MinimalTone,
        vm: MinimalAppsVM,
        hold: AppHold,
        searchEverything: (String) -> Unit,
    ) {
        val context = LocalContext.current
        if (results.isEmpty()) {
            LaunchedEffect(Unit) {
                isAtTop.value = true
                isAtBottom.value = true
            }
            Column(Modifier.fillMaxSize().padding(horizontal = EdgePadding), verticalArrangement = Arrangement.Bottom) {
                Text(
                    stringResource(R.string.minimal_search_no_matches),
                    color = tone.muted,
                    style = style(18.sp, FontWeight.W400),
                )
                Text(
                    stringResource(R.string.minimal_apps_search_everything),
                    modifier = Modifier.clickable(role = Role.Button) { searchEverything(query) }.padding(vertical = 12.dp),
                    color = tone.ink,
                    style = style(22.sp, FontWeight.W500),
                )
            }
            return
        }
        val list = rememberLazyListState()
        LaunchedEffect(query) { list.scrollToItem(0) }
        LaunchedEffect(list) {
            snapshotFlow { list.canScrollForward to list.canScrollBackward }.collect { (up, down) ->
                isAtTop.value = !up
                isAtBottom.value = !down
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, reverseLayout = true) {
            itemsIndexed(results) { i, entry ->
                AppRow(
                    entry = entry,
                    badge = remember(entry) { vm.badge(entry.app) }.collectAsStateWithLifecycle(null).value,
                    height = RowHeight,
                    selected = i == 0 && launchOnEnter,
                    tone = tone,
                    hold = hold,
                    onOpen = { bounds -> launcher.launch(context, entry.app, bounds) },
                )
            }
        }
    }

    @Composable
    private fun Content(data: AppGroups, tone: MinimalTone, vm: MinimalAppsVM, hold: AppHold, showLetters: Boolean) {
        val density = LocalDensity.current
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current

        var height by remember { mutableIntStateOf(0) }
        val box = remember { FloatArray(3) } // window x, y and width of this box
        var activeLetter by remember { mutableStateOf<String?>(null) }
        var over by remember { mutableIntStateOf(-1) }

        val count = data.letters.size
        val active = data.letters.indexOf(activeLetter).coerceAtLeast(0)
        val entries = remember(data) { data.groups.flatten() }
        val starts = remember(data) { groupStarts(data.groups.map { it.size }) }

        val stripHeight = minOf(height, with(density) { LettersHeight.roundToPx() })

        // Lens shapes for every possible active letter, so the gliding lens only interpolates.
        val shapes = remember(count, stripHeight) {
            Array(count) {
                lensTops(
                    count, it, stripHeight.toFloat(),
                    with(density) { ActiveCell.toPx() }, with(density) { MinCell.toPx() },
                )
            }
        }
        val rowPx = with(density) { RowHeight.roundToPx() }
        val list = rememberLazyListState()
        fun scrolled() = list.firstVisibleItemIndex * rowPx + list.firstVisibleItemScrollOffset

        // The lens centre as a fractional letter index. Only visuals follow it, the finger mapping
        // and haptics use the integer letter.
        val lens = remember { Animatable(active.toFloat()) }
        LaunchedEffect(active) { lens.animateTo(active.toFloat(), MinimalMotion.Snappy) }

        val latest = rememberUpdatedState(Triple(data, entries, starts))
        val latestTops = rememberUpdatedState(shapes)
        val stripTop = rememberUpdatedState(height - stripHeight)

        LaunchedEffect(list) {
            snapshotFlow { list.canScrollBackward to list.canScrollForward }.collect { (up, down) ->
                isAtTop.value = !up
                isAtBottom.value = !down
            }
        }

        // The letter follows the list while that is dragged or flung. Jumps from the strip don't
        // count as a scroll in progress, so they keep the letter that was picked.
        LaunchedEffect(list, rowPx) {
            snapshotFlow { if (list.isScrollInProgress) scrolled() else -1 }.collect {
                if (it < 0) return@collect
                val (d, all, s) = latest.value
                val row = anchorRow(it.toFloat(), height.toFloat(), rowPx.toFloat(), all.size)
                d.letters.getOrNull(groupAt(s, row))?.let { l -> activeLetter = l }
            }
        }

        // Every visit starts at the top
        LaunchedEffect(isActive) {
            if (!isActive) {
                list.scrollToItem(0)
                activeLetter = null
            }
        }

        // Picks the app under a finger that slid from the strip onto the list
        fun slideTo(y: Float) {
            val (d, all, s) = latest.value
            val i = rowAt(y, scrolled().toFloat(), rowPx.toFloat(), all.size)
            if (i == over) return
            over = i
            if (i >= 0) {
                activeLetter = d.letters[groupAt(s, i)]
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }

        val fingerY = remember { FloatArray(1) }
        var pull by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(pull != 0f) {
            if (pull == 0f) return@LaunchedEffect
            val speed = with(density) { EdgeSpeed.toPx() }
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                list.dispatchRawDelta(pull * speed * (now - last) / 1e9f)
                last = now
                if (pull != 0f) slideTo(fingerY[0])
            }
        }

        // Puts the apps of a letter next to it, as far as the ends of the list allow
        fun jumpTo(letter: Int) {
            val (d, all, s) = latest.value
            val t = latestTops.value[letter]
            val center = stripTop.value + (t[letter] + t[letter + 1]) / 2
            val top = listTop(d.groups[letter].size, rowPx.toFloat(), center, height.toFloat())
            val max = (all.size * rowPx - height).coerceAtLeast(0)
            val target = (s[letter] * rowPx - top.roundToInt()).coerceIn(0, max)
            list.requestScrollToItem(target / rowPx, target % rowPx)
            activeLetter = d.letters[letter]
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
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                itemsIndexed(entries) { i, entry ->
                    AppRow(
                        entry = entry,
                        badge = remember(entry) { vm.badge(entry.app) }.collectAsStateWithLifecycle(null).value,
                        height = with(density) { rowPx.toDp() },
                        selected = i == over,
                        tone = tone,
                        hold = hold,
                        onOpen = { bounds -> open(entry, bounds) },
                    )
                }
            }

            // The strip owns the whole gesture once a finger lands on it, also while the finger
            // slides left over the list (pointer events keep going to the node that got the down).
            if (showLetters) Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .width(StripWidth)
                    .height(with(density) { stripHeight.toDp() })
                    // Only matters when a finger lands, so it stays in the middle, where a thumb
                    // does, instead of following the letter
                    .systemGestureExclusion { c ->
                        val h = with(density) { ExclusionHeight.toPx() }
                        val t = ((c.size.height - h) / 2).coerceAtLeast(0f)
                        Rect(0f, t, c.size.width.toFloat(), t + h)
                    }
                    .pointerInput(rowPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            try {
                                var change = down
                                while (true) {
                                    // The system took the gesture over, e.g. for back. This isn't a lift.
                                    if (!change.pressed && change.isConsumed) break
                                    change.consume()
                                    val (d, all, _) = latest.value
                                    val pos = change.position
                                    if (pos.x >= 0f) {
                                        over = -1
                                        pull = 0f
                                        val i = letterAt(pos.y, size.height.toFloat(), d.letters.size)
                                        // The first touch always jumps, the list may have moved on
                                        if (i >= 0 && (change === down || d.letters[i] != activeLetter)) {
                                            jumpTo(i)
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                        }
                                    } else {
                                        // The list is taller than the strip
                                        val y = pos.y + stripTop.value
                                        fingerY[0] = y
                                        pull = edgePull(y, height.toFloat(), EdgeZone.toPx())
                                        slideTo(y)
                                    }
                                    if (!change.pressed) {
                                        val i = over
                                        if (i in all.indices) {
                                            val left = box[0] + EdgePadding.toPx()
                                            val y = box[1] + i * rowPx - scrolled()
                                            val width = box[2] - EdgePadding.toPx() - ListEndPadding.toPx()
                                            open(all[i], Rect(left, y, left + width, y + rowPx).roundToIntRect())
                                        }
                                        break
                                    }
                                    val event = awaitPointerEvent()
                                    change = event.changes.firstOrNull { it.id == down.id } ?: break
                                }
                            } finally {
                                over = -1
                                pull = 0f
                            }
                        }
                    }
            ) {
                Letters(data.letters, active, shapes, lens, stripHeight.toFloat(), tone, ::jumpTo)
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

private fun nameStyle(weight: FontWeight) = style(30.sp, weight).copy(letterSpacing = (-0.02).em)

@Composable
private fun rowText(entry: AppEntry, tone: MinimalTone): AnnotatedString {
    val workSuffix = stringResource(R.string.minimal_work_suffix)
    return remember(entry, tone, workSuffix) {
        buildAnnotatedString {
            append(entry.label)
            if (entry.isWork) {
                withStyle(SpanStyle(color = tone.muted, fontSize = 15.sp, fontWeight = FontWeight.W400)) {
                    append(" $workSuffix")
                }
            }
        }
    }
}

/**
 * One app. A tap opens it; a hold opens its shortcuts through [hold]. The row keeps its place in the
 * list while the menu is open, so a finger that is still down keeps feeding this gesture.
 */
@Composable
private fun AppRow(
    entry: AppEntry,
    badge: Int?,
    height: Dp,
    selected: Boolean,
    tone: MinimalTone,
    hold: AppHold,
    onOpen: (IntRect?) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { height.roundToPx().toFloat() }
    val bounds = remember { arrayOfNulls<IntRect>(1) }
    val windowTop = remember { FloatArray(1) }
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) MinimalMotion.PressScale else 1f, MinimalMotion.Snappy, label = "press")
    val nudge by MinimalMotion.nudge(selected, with(LocalDensity.current) { MinimalMotion.NudgeDistance.toPx() })
    val text = rowText(entry, tone)
    val showShortcuts = stringResource(R.string.minimal_show_shortcuts)
    val open by rememberUpdatedState(onOpen)
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned {
                bounds[0] = it.boundsInWindow().roundToIntRect()
                windowTop[0] = it.positionInWindow().y
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { open(bounds[0]); true }
                onLongClick(showShortcuts) { hold.begin(entry, windowTop[0], rowPx, badge); true }
            }
            .pointerInput(entry, hold) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Keeps the scaffold's tap and long press out; scrolling doesn't need an unconsumed down.
                    down.consume()
                    pressed = true
                    val slop = viewConfiguration.touchSlop
                    var lifted = false
                    // Null once the finger has stayed put long enough
                    val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed ||
                                (change.position - down.position).getDistance() > slop
                            ) return@withTimeoutOrNull
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                lifted = true
                                return@withTimeoutOrNull
                            }
                        }
                    }
                    pressed = false
                    if (early != null) {
                        if (lifted) open(bounds[0])
                        return@awaitEachGesture
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    hold.begin(entry, windowTop[0], rowPx, badge)
                    trackHold(down, sticky = false, hold, haptic) { windowTop[0] - hold.areaTop + it.position.y }
                }
            }
            .padding(start = EdgePadding, end = ListEndPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.graphicsLayer {
                translationX = nudge
                scaleX = press
                scaleY = press
                transformOrigin = TransformOrigin(0f, 0.5f)
                // The menu draws the held app itself, bold and in the same place
                alpha = if (hold.entry === entry) 0f else 1f
            }
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(1f, fill = false),
                color = tone.ink,
                style = nameStyle(if (selected) FontWeight.W800 else FontWeight.W300),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            badge?.let { MinimalBadge(it, tone.ink) }
        }
    }
}

/** Where a finger in hold mode is: on an item (its index), on the held app's name, or nowhere. */
private const val ON_NAME = -2
private const val ON_NOTHING = -1

private class HiddenApp(val entry: AppEntry, val previous: VisibilityLevel)
private class HoldAction(val label: Int, val run: () -> Unit)
private class HoldMenu(val shortcuts: List<AppShortcut>, val actions: List<HoldAction>)

/**
 * The shortcut menu of one app. It is drawn as an overlay over the list area, so the rows of the
 * list, and everything that assumes their height, stay as they are.
 */
private class AppHold(
    private val scope: CoroutineScope,
    private val load: suspend (AppEntry) -> HoldMenu,
    private val open: (SavableSearchable, IntRect) -> Unit,
) {
    var entry by mutableStateOf<AppEntry?>(null)
        private set
    var badge by mutableStateOf<Int?>(null)
        private set

    /** Null while loading */
    var menu by mutableStateOf<HoldMenu?>(null)
        private set
    var over by mutableIntStateOf(ON_NOTHING)
    var rowPx = 0f
        private set

    // The list area, in the window
    var areaTop = 0f
        private set
    private var areaLeft = 0f
    private var areaWidth = 0f
    var areaHeight by mutableFloatStateOf(0f)
        private set
    private var rowTop by mutableFloatStateOf(0f) // of the held app, in the area
    private var job: Job? = null

    val active get() = entry != null

    fun setArea(c: LayoutCoordinates) {
        val p = c.positionInWindow()
        areaLeft = p.x
        areaTop = p.y
        areaWidth = c.size.width.toFloat()
        areaHeight = c.size.height.toFloat()
    }

    fun begin(e: AppEntry, windowTop: Float, rowPx: Float, badge: Int?) {
        job?.cancel()
        this.rowPx = rowPx
        entry = e
        this.badge = badge
        menu = null
        over = ON_NAME
        rowTop = windowTop - areaTop
        job = scope.launch {
            val loaded = load(e)
            if (entry === e) menu = loaded
        }
    }

    fun close() {
        job?.cancel()
        job = null
        entry = null
        menu = null
        over = ON_NOTHING
    }

    /** Nothing is placed until the shortcuts are known, so the menu only grows once. */
    fun layout() = holdLayout(rowTop, areaHeight, rowPx, menu?.shortcuts?.size ?: 0, menu?.actions?.size ?: 0)

    fun target(y: Float): Int {
        val l = layout()
        if (y >= l.nameTop && y < l.nameTop + rowPx) return ON_NAME
        if (menu == null) return ON_NOTHING
        return l.tops.indexOfFirst { y >= it && y < it + rowPx }
    }

    private fun rect(top: Float) = IntRect(
        areaLeft.roundToInt(), (areaTop + top).roundToInt(),
        (areaLeft + areaWidth).roundToInt(), (areaTop + top + rowPx).roundToInt(),
    )

    fun pick(index: Int) {
        val l = layout()
        val items = menu ?: return
        if (index !in l.tops.indices) return
        if (index < l.shortcuts) open(items.shortcuts[index], rect(l.tops[index]))
        else items.actions[index - l.shortcuts].run()
        close()
    }

    fun openApp() {
        val e = entry ?: return
        open(e.app, rect(layout().nameTop))
        close()
    }

    /** The finger lifted at [y]. [sticky]: the menu was already open when this touch began. */
    fun release(y: Float, sticky: Boolean) {
        when (val t = target(y)) {
            ON_NAME -> if (sticky) openApp() else over = ON_NOTHING // lifting on the app keeps the menu
            ON_NOTHING -> close()
            else -> pick(t)
        }
    }
}

/** Follows one finger in hold mode until it lifts. [yOf] gives its y in the list area. */
private suspend fun AwaitPointerEventScope.trackHold(
    down: PointerInputChange,
    sticky: Boolean,
    hold: AppHold,
    haptic: HapticFeedback,
    yOf: (PointerInputChange) -> Float,
) {
    val startY = yOf(down)
    hold.over = hold.target(startY)
    var moved = sticky
    while (hold.active) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        // The system took the gesture over, e.g. for back. This isn't a lift.
        if (!change.pressed && change.isConsumed) break
        change.consume()
        val y = yOf(change)
        // The name may shift to fit the actions. A stationary lift must still keep the menu.
        if (abs(y - startY) > viewConfiguration.touchSlop) moved = true
        if (change.changedToUpIgnoreConsumed()) {
            if (moved) hold.release(y, sticky) else hold.over = ON_NOTHING
            return
        }
        if (!change.pressed) break
        if (!moved) continue
        val t = hold.target(y)
        if (t != hold.over) {
            hold.over = t
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    hold.close()
}

@Composable
private fun HoldOverlay(hold: AppHold, tone: MinimalTone) {
    val entry = hold.entry ?: return
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val layout = hold.layout()
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(hold.menu, hold.areaHeight) {
        if (hold.areaHeight < (layout.tops.size + 1) * hold.rowPx) keyboard?.hide()
    }
    val rowHeight = with(density) { hold.rowPx.toDp() }
    val text = rowText(entry, tone)
    Box(
        Modifier
            .fillMaxSize()
            // Takes every touch while the menu is open, also the ones that land outside of it
            .pointerInput(hold) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    trackHold(down, sticky = true, hold, haptic) { it.position.y }
                }
            }
    ) {
        Row(
            Modifier
                .offset { IntOffset(0, layout.nameTop.roundToInt()) }
                .fillMaxWidth()
                .height(rowHeight)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick { hold.openApp(); true }
                }
                .padding(start = EdgePadding, end = ListEndPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(1f, fill = false),
                color = tone.ink,
                style = nameStyle(FontWeight.W800),
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 30.sp, stepSize = 1.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            hold.badge?.let { MinimalBadge(it, tone.ink) }
        }
        val menu = hold.menu
        if (menu != null) layout.tops.forEachIndexed { k, top ->
            val action = k >= layout.shortcuts
            val label = if (action) stringResource(menu.actions[k - layout.shortcuts].label) else menu.shortcuts[k].label
            key(entry, k) {
                HoldItem(label, top, rowHeight, k, layout.below, hold.over == k, action, tone) { hold.pick(k) }
            }
        }
    }
}

/** A shortcut or app action. It fades in after the ones nearer the app and slides out from it. */
@Composable
private fun HoldItem(
    label: String,
    top: Float,
    height: Dp,
    index: Int,
    below: Boolean,
    lit: Boolean,
    action: Boolean,
    tone: MinimalTone,
    onPick: () -> Unit,
) {
    val density = LocalDensity.current
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delay = ((index + 1) * MinimalMotion.StaggerMs).coerceAtMost(MinimalMotion.MaxStaggerMs)
        alpha.animateTo(1f, MinimalMotion.out(MinimalMotion.ShortcutsInMs, delay))
    }
    val nudge by MinimalMotion.nudge(lit, with(density) { MinimalMotion.NudgeDistance.toPx() })
    val slide = with(density) { MinimalMotion.ShortcutSlide.toPx() } * if (below) -1 else 1
    Box(
        Modifier
            .offset { IntOffset(0, top.roundToInt()) }
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                this.alpha = alpha.value
                translationY = (1f - alpha.value) * slide
                translationX = nudge
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { onPick(); true }
            }
            .padding(start = EdgePadding, end = ListEndPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = if (action && !lit) tone.muted else tone.ink,
            style = nameStyle(if (lit) FontWeight.W700 else if (action) FontWeight.W400 else FontWeight.W300),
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
    val endPad = with(density) { 6.dp.toPx() }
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
                        .padding(end = 6.dp),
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
                        ).copy(lineHeight = 1.em),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(16.sp, lensTextSize(0f, true).sp, 1.sp),
                        overflow = TextOverflow.Visible, // the line is tighter than the glyphs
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
