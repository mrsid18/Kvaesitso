package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed

// The finger handling of "tap to open, hold, slide to an item, lift"

/** How a finger that may still become a hold turned out. */
internal sealed interface Press {
    /** Lifted in time. [up] is left for the caller to consume. */
    class Tap(val up: PointerInputChange) : Press

    /** Moved past the touch slop, was consumed elsewhere, or is gone */
    data object Cancelled : Press

    data object Held : Press
}

/** Waits until the finger of [down] lifts, moves away, or has stayed put for [millis]. */
internal suspend fun AwaitPointerEventScope.awaitHold(down: PointerInputChange, millis: Long): Press =
    withTimeoutOrNull(millis) {
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            if (change == null || change.isConsumed ||
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
            ) break
            if (change.changedToUpIgnoreConsumed()) return@withTimeoutOrNull Press.Tap(change)
        }
        Press.Cancelled
    } ?: Press.Held

/**
 * Follows the finger of [down] after the hold, consuming what it does, for as long as [active].
 * Returns the change that lifted it, or null when the gesture ended in any other way.
 */
internal suspend fun AwaitPointerEventScope.followHold(
    down: PointerInputChange,
    active: () -> Boolean = { true },
    onMove: (PointerInputChange) -> Unit,
): PointerInputChange? {
    while (active()) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        // The system took the gesture over, e.g. for back. This isn't a lift.
        if (!change.pressed && change.isConsumed) break
        change.consume()
        if (change.changedToUpIgnoreConsumed()) return change
        if (!change.pressed) break
        onMove(change)
    }
    return null
}
