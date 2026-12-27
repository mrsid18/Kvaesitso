package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.launcher.pages.PageMotion.out
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

internal val TabHeight = 48.dp
private val TabSlide = 48.dp
private val TabSwipeDistance = 56.dp // a slow swipe has to get this far
private val TabSwipeSpeed = 300.dp // per second, a quick one doesn't

/** Switches between the two tabs of a page. [swipe] is for the tabs, [rows] for what is below them. */
internal class TabSwitch(val swipe: Modifier, val rows: Modifier, val select: (Int) -> Unit)

/** The rows follow a swipe between the tabs a little, and come in from the side of the new tab. */
@Composable
internal fun rememberTabSwitch(
    tab: () -> Int,
    canSwipe: () -> Boolean = { true },
    onSwitch: (to: Int) -> Unit,
): TabSwitch {
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(0f) }
    val slidePx = with(LocalDensity.current) { TabSlide.toPx() }
    fun select(to: Int) {
        if (to == tab()) return
        val from = if (to > tab()) slidePx else -slidePx
        onSwitch(to)
        scope.launch {
            slide.snapTo(from)
            slide.animateTo(0f, out(PageMotion.SentenceMs))
        }
    }
    val swipe = Modifier.tabSwipe(
        canSwipe = { left -> canSwipe() && tab() == if (left) 0 else 1 },
        onDrag = { dx -> scope.launch { slide.snapTo((dx * 0.4f).coerceIn(-slidePx, slidePx)) } },
        onEnd = { switch ->
            if (switch) select(1 - tab())
            else scope.launch { slide.animateTo(0f, PageMotion.Snappy) }
        },
    )
    val rows = swipe.graphicsLayer {
        translationX = slide.value
        alpha = 1f - (abs(slide.value) / (slidePx * 2)).coerceAtMost(0.7f)
    }
    return TabSwitch(swipe, rows, ::select)
}

@Composable
internal fun PageTabs(
    names: List<Int>,
    tab: Int,
    switch: TabSwitch,
    tone: PageTone,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().then(switch.swipe), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        names.forEachIndexed { i, name ->
            val selected = tab == i
            Box(
                Modifier.height(TabHeight).selectable(selected, role = Role.Tab) { switch.select(i) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    stringResource(name),
                    style = TextStyle(
                        fontFamily = PageFontFamily,
                        fontSize = 18.sp,
                        fontWeight = if (selected) FontWeight.W700 else FontWeight.W400,
                        color = if (selected) tone.ink else tone.muted,
                    ),
                )
            }
        }
    }
}

/** The result of the last action, which a page shows in place of its hint for a moment. */
internal class Said(private val scope: CoroutineScope, private val millis: Long) {
    var text by mutableStateOf<String?>(null)
        private set
    private var timer: Job? = null

    fun say(text: String) {
        this.text = text
        timer?.cancel()
        timer = scope.launch {
            delay(millis)
            clear()
        }
    }

    fun clear() {
        text = null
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
