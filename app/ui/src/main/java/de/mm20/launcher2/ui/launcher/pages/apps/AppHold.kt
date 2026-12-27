package de.mm20.launcher2.ui.launcher.pages.apps

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.PageBadge
import de.mm20.launcher2.ui.launcher.pages.PageLauncher
import de.mm20.launcher2.ui.launcher.pages.PageMotion
import de.mm20.launcher2.ui.launcher.pages.PageTone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.koinInject

internal val HoldRowHeight = 46.dp

/** The hold menu of apps, for one page. Hiding an app can be undone for a while, see [HiddenRow]. */
@Composable
internal fun rememberAppHold(launcher: PageLauncher, isActive: Boolean): AppHold {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favorites: FavoritesService = koinInject()
    val hold = remember {
        lateinit var hold: AppHold
        hold = AppHold(
            scope,
            load = { e ->
                val app = e.app
                val shortcuts = launcher.shortcuts(app)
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
                            // Visibility writes preserve the original pin position.
                            hold.hidden = HiddenApp(e.label) { favorites.setVisibility(app, previous) }
                        }
                    })
                    if (app.canUninstall) add(HoldAction(R.string.menu_uninstall) { app.uninstall(context) })
                    add(HoldAction(R.string.menu_app_info) { app.openAppDetails(context) })
                }
                HoldMenu(shortcuts, actions)
            },
            open = { item, bounds -> launcher.launch(context, item, bounds) },
        )
        hold
    }
    LaunchedEffect(hold.hidden, isActive) {
        if (hold.hidden != null && isActive) delay(5000)
        hold.hidden = null
    }
    return hold
}

/** The part of a page with apps to hold. The menu covers it and fades [content] out. */
@Composable
internal fun HoldArea(
    hold: AppHold,
    tone: PageTone,
    modifier: Modifier = Modifier,
    rowPadding: PaddingValues = PaddingValues(),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable () -> Unit,
) {
    Box(modifier.onGloballyPositioned { hold.setArea(it) }) {
        // The names fade out under the menu, at once back in when it closes
        val names = remember(hold.entry) { Animatable(1f) }
        LaunchedEffect(hold.entry) {
            if (hold.active) names.animateTo(0f, PageMotion.out(PageMotion.NamesOutMs))
        }
        // Hidden from screen readers while the menu covers it
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = names.value }
                .then(if (hold.active) Modifier.clearAndSetSemantics { } else Modifier),
            contentAlignment = contentAlignment,
        ) { content() }
        if (hold.active) HoldOverlay(hold, tone, rowPadding)
    }
}

/** Says which app was hidden and offers to undo it. Nothing when there is none. */
@Composable
internal fun HiddenRow(hold: AppHold, tone: PageTone, padding: PaddingValues = PaddingValues()) {
    val item = hold.hidden ?: return
    val style = nameStyle(FontWeight.W400).copy(fontSize = 18.sp, lineHeight = 18.sp, letterSpacing = 0.em)
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.minimal_apps_hidden, item.label),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            color = tone.ink,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.action_undo),
            modifier = Modifier.clickable(role = Role.Button) {
                item.undo()
                hold.hidden = null
            }.padding(start = 28.dp, top = 14.dp, bottom = 14.dp),
            color = tone.ink,
            style = style.copy(fontWeight = FontWeight.W700),
        )
    }
}

/** Tap to open, hold for the menu. The finger that holds can slide to an item of it and lift. */
@Composable
internal fun Modifier.appHold(
    entry: AppEntry,
    hold: AppHold,
    badge: Int?,
    onPress: (Boolean) -> Unit,
    onOpen: (IntRect?) -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { HoldRowHeight.roundToPx().toFloat() }
    val bounds = remember { arrayOfNulls<IntRect>(1) }
    val windowTop = remember { FloatArray(1) }
    val showShortcuts = stringResource(R.string.minimal_show_shortcuts)
    val open by rememberUpdatedState(onOpen)
    val press by rememberUpdatedState(onPress)
    val currentBadge by rememberUpdatedState(badge)
    return this
        .onGloballyPositioned {
            bounds[0] = it.boundsInWindow().roundToIntRect()
            windowTop[0] = it.positionInWindow().y
        }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            onClick { open(bounds[0]); true }
            onLongClick(showShortcuts) { hold.begin(entry, windowTop[0], rowPx, currentBadge); true }
        }
        .pointerInput(entry, hold) {
            awaitEachGesture {
                val down = awaitFirstDown()
                // Keeps the scaffold's tap and long press out; scrolling doesn't need an unconsumed down.
                down.consume()
                press(true)
                val slop = viewConfiguration.touchSlop
                var lifted = false
                // Null once the finger has stayed put long enough
                val early = try {
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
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
                } finally {
                    press(false)
                }
                if (early != null) {
                    if (lifted) open(bounds[0])
                    return@awaitEachGesture
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                hold.begin(entry, windowTop[0], rowPx, currentBadge)
                trackHold(down, sticky = false, hold, haptic) { windowTop[0] - hold.areaTop + it.position.y }
            }
        }
}

/** Where a finger in hold mode is: on an item (its index), on the held app's name, or nowhere. */
private const val ON_NAME = -2
private const val ON_NOTHING = -1

internal class HiddenApp(val label: String, val undo: () -> Unit)
internal class HoldAction(val label: Int, val run: () -> Unit)
internal class HoldMenu(val shortcuts: List<AppShortcut>, val actions: List<HoldAction>)

/**
 * The shortcut menu of one app. It is drawn as an overlay over the list area, so the rows of the
 * list, and everything that assumes their height, stay as they are.
 */
internal class AppHold(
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

    /** The app that was just hidden, while that can be undone */
    var hidden by mutableStateOf<HiddenApp?>(null)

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
private fun HoldOverlay(hold: AppHold, tone: PageTone, padding: PaddingValues) {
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
                .padding(padding),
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
            hold.badge?.let { PageBadge(it, tone.ink) }
        }
        val menu = hold.menu
        if (menu != null) layout.tops.forEachIndexed { k, top ->
            val action = k >= layout.shortcuts
            val label = if (action) stringResource(menu.actions[k - layout.shortcuts].label) else menu.shortcuts[k].label
            key(entry, k) {
                HoldItem(label, top, rowHeight, k, layout.below, hold.over == k, action, tone, padding) { hold.pick(k) }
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
    tone: PageTone,
    padding: PaddingValues,
    onPick: () -> Unit,
) {
    val density = LocalDensity.current
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delay = ((index + 1) * PageMotion.StaggerMs).coerceAtMost(PageMotion.MaxStaggerMs)
        alpha.animateTo(1f, PageMotion.out(PageMotion.ShortcutsInMs, delay))
    }
    val nudge by PageMotion.nudge(lit, with(density) { PageMotion.NudgeDistance.toPx() })
    val slide = with(density) { PageMotion.ShortcutSlide.toPx() } * if (below) -1 else 1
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
            .padding(padding),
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
