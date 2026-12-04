package dev.glasscast.app.launcher.folderedit

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Velocity
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.SlotDirection

/** What is being dragged inside the folder editor. */
internal sealed interface FolderDragPayload {
    val packageName: String

    /** An app lifted off the focused compass arm at [index] of [direction]. */
    data class ArmApp(val direction: SlotDirection, val index: Int, override val packageName: String) : FolderDragPayload

    /** An app pulled out of the app tray (or the pending app dropped in from Search). */
    data class TrayApp(override val packageName: String) : FolderDragPayload
}

/**
 * The focused arm as a drop target, in root coordinates: its app centres (step 1 first), the
 * outward unit [axis] from the compass [origin], and the tinted [rect] around it.
 */
internal data class ArmTarget(
    val direction: SlotDirection,
    val origin: Offset,
    val axis: Offset,
    val slots: List<Offset>,
    val rect: Rect,
) {
    private fun along(point: Offset): Float = (point - origin).let { it.x * axis.x + it.y * axis.y }

    /** Where a lifted arm app lands: how many of its siblings sit nearer the centre than the pointer. */
    fun reorderIndex(from: Int, pointer: Offset): Int {
        val at = along(pointer)
        return slots.indices.count { it != from && along(slots[it]) < at }
    }

    /** Which gap (0..slots.size) a tray app would be inserted at. */
    fun gapIndex(pointer: Offset): Int {
        val at = along(pointer)
        return slots.count { along(it) < at }
    }
}

/**
 * Active drag in the folder editor: payload, pointer (root coordinates), the drop-target registry
 * and what the pointer currently hovers. Target registries are plain fields: they only feed hit tests.
 */
@Stable
internal class FolderDragState {
    var payload by mutableStateOf<FolderDragPayload?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var lifted by mutableStateOf(false)
        private set

    var hoveredDirection by mutableStateOf<SlotDirection?>(null)
        private set

    /** Arm drags: the index the app would land on. Tray drags: the arm gap it would insert at. */
    var hoveredInsertIndex by mutableStateOf<Int?>(null)
        private set
    var overTrash by mutableStateOf(false)
        private set

    /** An arm drag pulled more than the band away from its arm. */
    var leftArm by mutableStateOf(false)
        private set

    /** Chains already committed to the store but not yet echoed back, so drops never flicker. */
    var optimistic by mutableStateOf<Map<SlotDirection, List<String>>>(emptyMap())

    val sideRects = HashMap<SlotDirection, Rect>()
    var arm: ArmTarget? = null
    var trayRect = Rect.Zero

    /** Package of the latest drag; kept after drop so the ghost can fade out. */
    var lastPackage by mutableStateOf<String?>(null)
        private set

    val isDragging: Boolean get() = payload != null

    fun chainFor(slot: GestureSlot, direction: SlotDirection): List<String> =
        optimistic[direction] ?: slot.appsFor(direction)

    fun start(payload: FolderDragPayload, pointer: Offset, lifted: Boolean) {
        this.payload = payload
        lastPackage = payload.packageName
        this.lifted = lifted
        this.pointer = pointer
        hoveredDirection = null
        hoveredInsertIndex = (payload as? FolderDragPayload.ArmApp)?.index
        overTrash = false
        leftArm = false
    }

    /**
     * Moves the pointer and re-hit-tests every target. [bandPx] is how far an arm drag may wander off
     * its arm before it leaves it; [canInsert] says whether a tray app may land in the focused arm.
     * Returns true when the hovered target changed (for a haptic tick).
     */
    fun move(
        pointer: Offset,
        bandPx: Float,
        canInsert: Boolean,
        canDrop: (SlotDirection) -> Boolean,
    ): Boolean {
        val active = payload ?: return false
        this.pointer = pointer
        val before = Triple(hoveredDirection, hoveredInsertIndex, overTrash)
        val arm = arm
        when (active) {
            is FolderDragPayload.ArmApp -> {
                val ownArm = arm?.takeIf { it.direction == active.direction }
                leftArm = ownArm == null || !ownArm.rect.inflate(bandPx).contains(pointer)
                if (!leftArm && ownArm != null) {
                    hoveredDirection = null
                    overTrash = false
                    hoveredInsertIndex = if (active.direction == SlotDirection.CENTER) {
                        active.index
                    } else {
                        ownArm.reorderIndex(active.index, pointer)
                    }
                } else {
                    hoveredInsertIndex = null
                    hoveredDirection = sideHit(pointer)?.takeIf { it != active.direction && canDrop(it) }
                    overTrash = hoveredDirection == null && trayRect.contains(pointer)
                }
            }
            is FolderDragPayload.TrayApp -> {
                overTrash = false
                if (canInsert && arm != null && arm.direction != SlotDirection.CENTER && arm.rect.contains(pointer)) {
                    hoveredDirection = null
                    hoveredInsertIndex = arm.gapIndex(pointer)
                } else {
                    hoveredInsertIndex = null
                    hoveredDirection = sideHit(pointer)?.takeIf(canDrop)
                }
            }
        }
        return before != Triple(hoveredDirection, hoveredInsertIndex, overTrash)
    }

    fun clear() {
        payload = null
        lifted = false
        hoveredDirection = null
        hoveredInsertIndex = null
        overTrash = false
        leftArm = false
    }

    private fun sideHit(pointer: Offset): SlotDirection? =
        sideRects.entries.firstOrNull { it.value.contains(pointer) }?.key
}

/** Drag callbacks every draggable in the editor shares; positions are in root coordinates. */
internal class FolderDragHandlers(
    val onStart: (payload: FolderDragPayload, rootPosition: Offset, lifted: Boolean) -> Unit,
    val onMove: (rootPosition: Offset) -> Unit,
    val onEnd: (velocity: Velocity, travel: Offset) -> Unit,
    val onCancel: () -> Unit,
)
