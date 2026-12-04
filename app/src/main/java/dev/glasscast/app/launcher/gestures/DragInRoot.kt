package dev.glasscast.app.launcher.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

/**
 * Long-press drag in root coordinates, shared by the folder editor's strip and tray.
 *
 * Holding still for [holdMillis] lifts the item. Before that, movement past touch slop either starts
 * the drag right away when [startEarly] accepts the delta (e.g. a downward flick or an upward pull
 * toward a drop target) or yields the gesture so a parent (a scrolling row) can take it.
 * Taps are never consumed, so a `clickable` earlier in the chain still fires.
 *
 * [onEnd] receives the release velocity in px/s and the total pointer travel since touch-down.
 */
internal fun Modifier.longPressDragInRoot(
    key: Any?,
    holdMillis: Long = 200L,
    enabled: Boolean = true,
    startEarly: (delta: Offset) -> Boolean = { false },
    onStart: (rootPosition: Offset, lifted: Boolean) -> Unit,
    onMove: (rootPosition: Offset) -> Unit,
    onEnd: (velocity: Velocity, travel: Offset) -> Unit,
    onCancel: () -> Unit,
): Modifier = composed {
    val early by rememberUpdatedState(startEarly)
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val cancel by rememberUpdatedState(onCancel)
    val holder = remember { CoordinatesHolder() }

    fun toRoot(local: Offset): Offset {
        val layout = holder.coordinates?.takeIf { it.isAttached } ?: return local
        return layout.localToRoot(local)
    }

    onGloballyPositioned { holder.coordinates = it }.then(
        if (!enabled) {
            Modifier
        } else {
            Modifier.pointerInput(key) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var finished = false
                    try {
                        while (true) {
                            val event = if (dragging) {
                                awaitPointerEvent()
                            } else {
                                val elapsed = currentEvent.changes.firstOrNull()?.uptimeMillis?.minus(down.uptimeMillis) ?: 0L
                                withTimeoutOrNull((holdMillis - elapsed).coerceAtLeast(1L)) { awaitPointerEvent() }
                            }
                            if (event == null) {
                                // Held in place long enough: lift.
                                dragging = true
                                start(toRoot(down.position), true)
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (event.changes.any { it.id != down.id && it.pressed }) break
                            if (!dragging && change.isConsumed) break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                    finished = true
                                    end(tracker.calculateVelocity(), change.position - down.position)
                                }
                                break
                            }
                            if (!dragging) {
                                val delta = change.position - down.position
                                if (abs(delta.x) > slop || abs(delta.y) > slop) {
                                    if (!early(delta)) break
                                    dragging = true
                                    change.consume()
                                    start(toRoot(change.position), false)
                                }
                            } else {
                                change.consume()
                                move(toRoot(change.position))
                            }
                        }
                    } finally {
                        if (dragging && !finished) cancel()
                    }
                }
            }
        },
    )
}

private class CoordinatesHolder {
    var coordinates: LayoutCoordinates? = null
}
