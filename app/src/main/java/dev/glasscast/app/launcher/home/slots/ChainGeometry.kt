package dev.glasscast.app.launcher.home.slots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.glasscast.app.core.icons.SlotDirection
import kotlin.math.abs

/** Hold duration on a folder tile before it opens the editor. */
internal const val SlotHoldMillis = 420L

/** Delay after drag-slop before the directional chain blooms (fast flicks launch the first item). */
internal const val ChainRevealDelayMillis = 135L

/** Distance between consecutive chain item centers; item i sits at (i + 1) * pitch from the anchor. */
internal val ChainPitch = 68.dp

/** Inset from overlay edges that chain item centers must respect (10dp padding + 27dp item radius). */
internal val ChainSafePad = 37.dp

internal data class SlotAim(val direction: SlotDirection, val stepIndex: Int)

/**
 * Live state of a revealed folder drag. [committed] is sent once, right before the drag clears, when the
 * release launched an item, so the preview can collapse quickly instead of retracting like a cancel.
 */
internal data class SlotDrag(
    val slotIndex: Int,
    val centerInRoot: Offset,
    val aim: SlotAim?,
    val committed: Boolean = false,
)

internal data class ChainLayout(
    val centers: List<Offset>,
    val isWrapped: Boolean,
)

internal fun Offset.slotDirection(): SlotDirection = when {
    abs(x) > abs(y) -> if (x < 0) SlotDirection.LEFT else SlotDirection.RIGHT
    else -> if (y < 0) SlotDirection.UP else SlotDirection.DOWN
}

internal fun Offset.axisProjection(direction: SlotDirection): Float = when (direction) {
    SlotDirection.UP -> -y
    SlotDirection.DOWN -> y
    SlotDirection.LEFT -> -x
    SlotDirection.RIGHT -> x
    SlotDirection.CENTER -> 0f
}

internal fun Offset.perpProjection(direction: SlotDirection): Float = when (direction) {
    SlotDirection.UP, SlotDirection.DOWN -> abs(x)
    SlotDirection.LEFT, SlotDirection.RIGHT -> abs(y)
    SlotDirection.CENTER -> 0f
}

/**
 * Shared chain geometry used by BOTH touch aiming ([GestureSlotTile]) and rendering ([DirectionalPreview]),
 * so wrapped edge chains (such as bottom-row DOWN) match visual icon positions 1:1.
 */
internal fun computeChainLayout(
    anchor: Offset,
    direction: SlotDirection,
    count: Int,
    rootSize: IntSize,
    pitch: Float,
    safePad: Float,
): ChainLayout {
    if (count <= 0 || direction == SlotDirection.CENTER) return ChainLayout(emptyList(), false)
    val step = when (direction) {
        SlotDirection.LEFT -> Offset(-pitch, 0f)
        SlotDirection.RIGHT -> Offset(pitch, 0f)
        SlotDirection.UP -> Offset(0f, -pitch)
        SlotDirection.DOWN -> Offset(0f, pitch)
        SlotDirection.CENTER -> Offset.Zero
    }
    val straight = List(count) { i -> anchor + step * (i + 1).toFloat() }
    if (rootSize.width <= 0 || rootSize.height <= 0) return ChainLayout(straight, false)

    val edgeX = safePad.coerceAtMost(rootSize.width / 2f)
    val edgeY = safePad.coerceAtMost(rootSize.height / 2f)
    val safe = Rect(edgeX, edgeY, rootSize.width - edgeX, rootSize.height - edgeY)

    if (straight.all { it in safe }) {
        return ChainLayout(straight, isWrapped = false)
    }

    return when (direction) {
        SlotDirection.DOWN, SlotDirection.UP -> {
            // Not enough vertical room: lay out in a single clean horizontal row expanding inward.
            val rowY = (anchor.y + step.y).coerceIn(safe.top, safe.bottom)
            val expandDir = if (anchor.x > rootSize.width / 2f) -1f else 1f
            val rowPitch = if (count > 1) {
                (safe.width / (count - 1)).coerceAtMost(pitch)
            } else {
                pitch
            }
            val span = (count - 1) * rowPitch
            var startX = anchor.x.coerceIn(safe.left, safe.right)
            val endX = startX + expandDir * span
            if (endX < safe.left) startX = (safe.left + span).coerceAtMost(safe.right)
            if (endX > safe.right) startX = (safe.right - span).coerceAtLeast(safe.left)
            val centers = List(count) { i ->
                Offset((startX + expandDir * rowPitch * i).coerceIn(safe.left, safe.right), rowY)
            }
            ChainLayout(centers, isWrapped = true)
        }
        SlotDirection.LEFT, SlotDirection.RIGHT -> {
            // Not enough horizontal room: extend horizontally as far as fits, then bend cleanly UP.
            val centers = mutableListOf<Offset>()
            var lastX = anchor.x
            var turnedUp = false
            var upStep = 0
            for (i in 0 until count) {
                if (!turnedUp) {
                    val candidateX = anchor.x + step.x * (i + 1).toFloat()
                    if (candidateX in safe.left..safe.right) {
                        lastX = candidateX
                        centers += Offset(candidateX, anchor.y.coerceIn(safe.top, safe.bottom))
                        continue
                    } else {
                        turnedUp = true
                        if (i == 0) {
                            lastX = candidateX.coerceIn(safe.left, safe.right)
                            centers += Offset(lastX, anchor.y.coerceIn(safe.top, safe.bottom))
                            continue
                        }
                    }
                }
                upStep += 1
                val y = (anchor.y - pitch * upStep).coerceIn(safe.top, safe.bottom)
                centers += Offset(lastX, y)
            }
            ChainLayout(centers, isWrapped = true)
        }
        SlotDirection.CENTER -> ChainLayout(emptyList(), false)
    }
}
