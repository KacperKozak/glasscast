package dev.glasscast.app.launcher.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import dev.glasscast.app.launcher.state.LauncherController
import dev.glasscast.app.launcher.state.OccupiedRegions
import kotlin.math.abs

private enum class SearchSwipe { OPEN, CLOSE }

/**
 * Root Home gestures: swipe up to open Search, swipe down to close it, swipe down on Home to pull
 * the notification shade, and an optional long-press on empty Home space.
 *
 * @param canSwipeDown whether a downward drag starting at the point may close Search (false while
 *   the result list can still scroll that way).
 * @param onCloseSearch closes Search with the given progress velocity (caller also hides the IME).
 */
@Composable
fun Modifier.homeGestures(
    controller: LauncherController,
    occupiedRegions: OccupiedRegions,
    canSwipeDown: (Offset) -> Boolean,
    onCloseSearch: (Float) -> Unit,
    onExpandNotifications: () -> Unit,
    onEmptySpaceLongPress: (() -> Unit)? = null,
    onLongPressFingerLifted: (() -> Unit)? = null,
): Modifier {
    val canSwipeDownState by rememberUpdatedState(canSwipeDown)
    val closeSearch by rememberUpdatedState(onCloseSearch)
    val expandNotifications by rememberUpdatedState(onExpandNotifications)
    val longPress by rememberUpdatedState(onEmptySpaceLongPress)
    val longPressLifted by rememberUpdatedState(onLongPressFingerLifted)

    fun swipeMode(): SearchSwipe? = when {
        controller.modalOpen || controller.appDragging -> null
        controller.isSearchOpen -> SearchSwipe.CLOSE
        else -> SearchSwipe.OPEN
    }

    fun finishSwipe(mode: SearchSwipe, progress: Float, velocityY: Float, progressVelocity: Float) {
        fun velocityToward(open: Boolean) =
            if (open) progressVelocity.coerceIn(0f, 4f) else progressVelocity.coerceIn(-4f, 0f)

        when (mode) {
            SearchSwipe.OPEN -> {
                val open = when {
                    velocityY > 250f -> false
                    velocityY < -450f -> true
                    else -> progress > 0.38f
                }
                if (open) controller.settleSearch(true, velocityToward(true)) else closeSearch(velocityToward(false))
            }
            SearchSwipe.CLOSE -> when {
                velocityY < -250f -> controller.settleSearch(open = true, initialVelocity = velocityToward(true))
                velocityY > 450f || progress < 0.62f -> closeSearch(velocityToward(false))
                else -> controller.settleSearch(open = true)
            }
        }
    }

    return pointerInput(controller, occupiedRegions) {
        val dragRangePx = 260.dp.toPx()
        val notifyDragRangePx = 150.dp.toPx()
        val longPressDelay = viewConfiguration.longPressTimeoutMillis + 50L
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val mode = swipeMode() ?: return@awaitEachGesture
            val pass = if (mode == SearchSwipe.CLOSE) PointerEventPass.Initial else PointerEventPass.Main
            var downConsumed = down.isConsumed
            if (pass == PointerEventPass.Main) {
                val mainDown = awaitPointerEvent(pass)
                downConsumed = mainDown.changes.firstOrNull { it.id == down.id }?.isConsumed ?: true
            }
            if (mode == SearchSwipe.CLOSE && !canSwipeDownState(down.position)) return@awaitEachGesture

            fun longPressAllowed() = longPress != null &&
                controller.isIdle &&
                controller.calendarBlur == 0f &&
                !controller.appDragging
            var longPressArmed = mode == SearchSwipe.OPEN &&
                longPressAllowed() &&
                !downConsumed &&
                !occupiedRegions.contains(down.position)
            val longPressDeadline = down.uptimeMillis + longPressDelay
            var longPressFired = false

            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var progress = controller.searchProgress.value
            var notifyPull = controller.notifyProgress.value
            var lastY = down.position.y
            var lastSampleTime = down.uptimeMillis
            var lastMotionTime = down.uptimeMillis
            var lastMotionVelocity = 0f
            var dragging = false
            var pullingNotifications = false
            var released = false
            try {
                while (swipeMode() == mode) {
                    val event: PointerEvent = if (longPressArmed) {
                        val remaining = (longPressDeadline - lastSampleTime).coerceAtLeast(1L)
                        withTimeoutOrNull(remaining) { awaitPointerEvent(pass) }
                    } else {
                        awaitPointerEvent(pass)
                    } ?: run {
                        // Held still past the long-press timeout on empty Home space.
                        if (longPressAllowed()) {
                            longPressFired = true
                            longPress?.invoke()
                        }
                        null
                    } ?: break
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break

                    if (!change.pressed) {
                        if (pullingNotifications) {
                            change.consume()
                            released = true
                            val velocityY = releaseVelocity(change.uptimeMillis, lastMotionTime, tracker, lastMotionVelocity)
                            val shouldExpand = velocityY >= -250f && (
                                notifyPull >= 0.55f || (velocityY > 550f && notifyPull >= 0.25f)
                            )
                            if (shouldExpand) expandNotifications()
                            controller.resetNotifyPull()
                        } else if (dragging) {
                            change.consume()
                            released = true
                            val velocityY = releaseVelocity(change.uptimeMillis, lastMotionTime, tracker, lastMotionVelocity)
                            finishSwipe(mode, progress, velocityY, -velocityY / dragRangePx)
                        }
                        break
                    }

                    val movementY = change.position.y - change.previousPosition.y
                    if (abs(movementY) >= 1f) {
                        // Fit the final direction so the earlier pull cannot outweigh a quick reversal.
                        if (movementY * lastMotionVelocity < 0f) {
                            tracker.resetTracking()
                            tracker.addPosition(lastSampleTime, change.previousPosition)
                        }
                        lastMotionVelocity = movementY * 1000f / (change.uptimeMillis - lastSampleTime).coerceAtLeast(8L)
                        lastMotionTime = change.uptimeMillis
                    }
                    tracker.addPointerInputChange(change)
                    lastSampleTime = change.uptimeMillis
                    if (!dragging && !pullingNotifications) {
                        val displacement = change.position - down.position
                        if (displacement.getDistance() > viewConfiguration.touchSlop) longPressArmed = false
                        if (abs(displacement.x) > viewConfiguration.touchSlop &&
                            abs(displacement.x) > abs(displacement.y)
                        ) break
                        if (abs(displacement.y) > viewConfiguration.touchSlop) {
                            if (mode == SearchSwipe.OPEN && displacement.y > 0f) {
                                controller.cancelNotifyMotion()
                                notifyPull = controller.notifyProgress.value
                                pullingNotifications = true
                                lastY += viewConfiguration.touchSlop
                            } else if ((displacement.y < 0f) != (mode == SearchSwipe.OPEN)) {
                                break
                            } else {
                                controller.cancelSearchMotion()
                                progress = controller.searchProgress.value
                                dragging = true
                                lastY += if (mode == SearchSwipe.OPEN) {
                                    -viewConfiguration.touchSlop
                                } else {
                                    viewConfiguration.touchSlop
                                }
                            }
                        }
                    }

                    if (pullingNotifications) {
                        change.consume()
                        notifyPull = (notifyPull + (change.position.y - lastY) / notifyDragRangePx).coerceIn(0f, 1f)
                        lastY = change.position.y
                        controller.snapNotify(notifyPull)
                    } else if (dragging) {
                        change.consume()
                        progress = (progress - (change.position.y - lastY) / dragRangePx).coerceIn(0f, 1f)
                        lastY = change.position.y
                        controller.snapSearch(progress)
                    } else if (pass == PointerEventPass.Initial) {
                        // A long-press app drag or text selection can claim the pointer first.
                        awaitPointerEvent(PointerEventPass.Final)
                        if (change.isConsumed) break
                    }
                }
            } finally {
                if (dragging && !released) controller.settleSearch(open = mode == SearchSwipe.CLOSE)
                if (pullingNotifications && !released) controller.resetNotifyPull()
            }

            if (longPressFired) {
                try {
                    consumeUntilAllUp()
                } finally {
                    longPressLifted?.invoke()
                }
            }
        }
    }
}

private fun releaseVelocity(
    releaseTime: Long,
    lastMotionTime: Long,
    tracker: VelocityTracker,
    lastMotionVelocity: Float,
): Float = if (releaseTime - lastMotionTime <= 40L) {
    val estimate = tracker.calculateVelocity().y
    if (estimate * lastMotionVelocity > 0f) estimate else lastMotionVelocity
} else {
    0f
}

/** Swallows the rest of a gesture that a long-press claimed, so nothing under it clicks or drags. */
private suspend fun AwaitPointerEventScope.consumeUntilAllUp() {
    if (currentEvent.changes.none { it.pressed }) return
    do {
        // Initial pass runs parent-first, so children never see these events unconsumed.
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}
