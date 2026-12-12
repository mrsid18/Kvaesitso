package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.preferences.MetroTileConfig
import kotlin.math.roundToInt

internal class MetroGrid(width: Int, private val rowHeight: Float, private val gap: Float) {
    private val columnPitch = (width + gap) / 4f
    private val rowPitch = rowHeight + gap

    private fun snap(px: Float) = px.roundToInt().toFloat()

    fun bounds(slot: TileSlot) = MetroTileRect(
        snap(slot.column * columnPitch), snap(slot.row * rowPitch),
        snap((slot.column + slot.width) * columnPitch - gap), snap(slot.bottom * rowPitch - gap),
    )
}

@Stable
internal class MetroDrag(
    val id: String,
    tiles: List<MetroTileConfig>,
    val grab: Offset,
    start: Offset,
) {
    private val rules = MetroDragOrder(tiles, id)
    var order by mutableStateOf(tiles)
        private set
    var pointer by mutableStateOf(start)

    fun hover(scroll: Int, targets: List<Pair<String, MetroTileRect>>, margin: Float) {
        order = rules.hover(pointer.x, pointer.y + scroll, margin, targets)
    }

    fun finish(cancelled: Boolean): List<MetroTileConfig> = rules.finish(cancelled)
}

internal class MetroDrop(val id: String, position: Offset, val velocity: Offset) {
    val offset = Animatable(position, Offset.VectorConverter)
}
internal data class MetroDepartingTile(val tile: SheetTile, val slot: TileSlot, val rows: Int)

@Composable
internal fun Modifier.metroDragTiles(
    editor: MetroEditor?,
    order: List<MetroTileConfig>,
    targets: List<Pair<String, MetroTileRect>>,
    scroll: ScrollState,
    viewportHeight: Float,
    onCommit: (List<String>) -> Unit,
): Modifier {
    val activeTargets by rememberUpdatedState(targets)
    val activeOrder by rememberUpdatedState(order)
    val commit by rememberUpdatedState(onCommit)
    val motion = metroAnimationScale()
    val margin = with(LocalDensity.current) { 4.dp.toPx() }
    val edge = with(LocalDensity.current) { 52.dp.toPx() }.coerceAtMost(viewportHeight / 3f)
    val speed = with(LocalDensity.current) { 780.dp.toPx() }
    val active = editor?.drag
    LaunchedEffect(active, scroll, edge, viewportHeight) {
        if (active == null || edge <= 0f) return@LaunchedEffect
        scroll.stopScroll()
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val y = active.pointer.y
            val proximity = when {
                y < edge -> (y / edge - 1f).coerceAtLeast(-1f)
                y > viewportHeight - edge -> ((y - viewportHeight + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            val previous = scroll.value
            scroll.dispatchRawDelta(proximity * speed * ((now - last) / 1e9f).coerceAtMost(0.05f))
            if (scroll.value != previous) active.hover(scroll.value, activeTargets, margin)
            last = now
        }
    }

    return if (editor == null) this else pointerInput(editor, scroll, margin) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val x = down.position.x
            val y = down.position.y + scroll.value
            val drop = editor.drop?.takeIf { metroMotionEnabled(motion()) }
            val atDrop = drop?.let {
                activeTargets.firstOrNull { (id, _) -> id == drop.id }?.let { (id, rect) ->
                    val at = drop.offset.value
                    val moved = MetroTileRect(at.x, at.y, at.x + rect.right - rect.left, at.y + rect.bottom - rect.top)
                    (id to moved).takeIf { moved.contains(x, y) }
                }
            }
            val (id, bounds) = atDrop ?: activeTargets.firstOrNull { (id, rect) -> id != drop?.id && rect.contains(x, y) }
                ?: return@awaitEachGesture
            val velocity = VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            var drag: MetroDrag? = null
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    velocity.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) {
                        drag?.takeIf { editor.drag === it }?.let {
                            change.consume()
                            val result = it.finish(cancelled = false)
                            val release = velocity.calculateVelocity()
                            editor.drop = MetroDrop(id, it.pointer - it.grab + Offset(0f, scroll.value.toFloat()),
                                Offset(release.x, release.y))
                            if (result != activeOrder) commit(result.map { tile -> tile.id })
                        }
                        break
                    }
                    if (drag == null && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        drag = MetroDrag(id, activeOrder, Offset(x - bounds.left, y - bounds.top), change.position)
                        editor.selected = id
                        editor.drop = null
                        editor.drag = drag
                    }
                    drag?.let {
                        change.consume()
                        it.pointer = change.position
                        it.hover(scroll.value, activeTargets, margin)
                    }
                }
            } finally {
                // The preview is separate from the saved list, so cancellation needs no write.
                drag?.let {
                    if (editor.drag === it) {
                        if (editor.drop == null) editor.drop = MetroDrop(id,
                            it.pointer - it.grab + Offset(0f, scroll.value.toFloat()), Offset.Zero)
                        editor.drag = null
                    }
                }
            }
        }
    }
}

@Stable
internal class MetroEditor {
    var selected by mutableStateOf<String?>(null)
    var undo by mutableStateOf<Pair<UnpinnedTile, String>?>(null)
    var drag by mutableStateOf<MetroDrag?>(null)
    var drop by mutableStateOf<MetroDrop?>(null)
    var departing by mutableStateOf<Map<String, MetroDepartingTile>>(emptyMap())
    var picker by mutableStateOf(false)
    var reveal by mutableStateOf<Set<String>>(emptySet())
    var draft by mutableStateOf<List<MetroTileConfig>>(emptyList())
        private set
    var personChoices by mutableStateOf<List<MetroTileConfig>>(emptyList())
        private set

    fun toggle(tile: MetroTileConfig) {
        draft = if (draft.any { it.sameTile(tile) }) draft.filterNot { it.sameTile(tile) } else draft + tile
    }

    fun choosePerson(tile: MetroTileConfig) {
        personChoices = personChoices.addTiles(listOf(tile))
        draft = draft.addTiles(listOf(tile))
    }

    fun closePicker() {
        draft = emptyList()
        personChoices = emptyList()
        picker = false
    }
}
