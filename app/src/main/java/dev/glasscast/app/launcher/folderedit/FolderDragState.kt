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

    /** An app lifted out of the chain strip at [index] of [direction]. */
    data class StripApp(val direction: SlotDirection, val index: Int, override val packageName: String) : FolderDragPayload

    /** An app pulled out of the app tray (or the pending app dropped in from Search). */
    data class TrayApp(override val packageName: String) : FolderDragPayload
}

/**
 * Active drag in the folder editor: payload, pointer (root coordinates), the drop-target registry
 * and what the pointer currently hovers. Rect registries are plain maps: they only feed hit tests.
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

    /** Strip drags: the index the app would land on. Tray drags: the strip gap it would insert at. */
    var hoveredInsertIndex by mutableStateOf<Int?>(null)
        private set
    var overTrash by mutableStateOf(false)
        private set

    /** A strip drag pulled more than the band height away from the strip. */
    var leftStrip by mutableStateOf(false)
        private set

    /** Chains already committed to the store but not yet echoed back, so drops never flicker. */
    var optimistic by mutableStateOf<Map<SlotDirection, List<String>>>(emptyMap())

    val compassRects = HashMap<SlotDirection, Rect>()
    val stripSlotRects = HashMap<Int, Rect>()
    var stripRect = Rect.Zero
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
        hoveredInsertIndex = (payload as? FolderDragPayload.StripApp)?.index
        overTrash = false
        leftStrip = false
    }

    /**
     * Moves the pointer and re-hit-tests every target. [stripCount] is how many apps the strip shows;
     * [bandPx] is how far a strip drag may wander vertically before it leaves the strip;
     * [canInsert] says whether a tray app may land in the strip at all.
     * Returns true when the hovered target changed (for a haptic tick).
     */
    fun move(
        pointer: Offset,
        stripCount: Int,
        bandPx: Float,
        canInsert: Boolean,
        canDrop: (SlotDirection) -> Boolean,
    ): Boolean {
        val active = payload ?: return false
        this.pointer = pointer
        val before = Triple(hoveredDirection, hoveredInsertIndex, overTrash)
        when (active) {
            is FolderDragPayload.StripApp -> {
                val band = Rect(stripRect.left - bandPx, stripRect.top - bandPx, stripRect.right + bandPx, stripRect.bottom + bandPx)
                leftStrip = stripRect == Rect.Zero || !band.contains(pointer)
                if (!leftStrip) {
                    hoveredDirection = null
                    overTrash = false
                    hoveredInsertIndex = reorderIndex(active.index, stripCount, pointer.x)
                } else {
                    hoveredInsertIndex = null
                    hoveredDirection = compassHit(pointer)?.takeIf { it != active.direction && canDrop(it) }
                    overTrash = hoveredDirection == null && trayRect.contains(pointer)
                }
            }
            is FolderDragPayload.TrayApp -> {
                overTrash = false
                hoveredDirection = compassHit(pointer)?.takeIf(canDrop)
                hoveredInsertIndex = if (canInsert && hoveredDirection == null && stripRect.contains(pointer)) {
                    gapIndex(stripCount, pointer.x)
                } else {
                    null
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
        leftStrip = false
    }

    private fun compassHit(pointer: Offset): SlotDirection? =
        compassRects.entries.firstOrNull { it.value.contains(pointer) }?.key

    private fun centerX(index: Int): Float? = stripSlotRects[index]?.center?.x

    /** Where a lifted strip app lands: how many of its siblings sit left of the pointer. */
    private fun reorderIndex(from: Int, count: Int, x: Float): Int =
        (0 until count).count { it != from && (centerX(it) ?: Float.MAX_VALUE) < x }

    /** Which strip gap (0..count) a tray app would be inserted at. */
    private fun gapIndex(count: Int, x: Float): Int =
        (0 until count).count { (centerX(it) ?: Float.MAX_VALUE) < x }
}

/** Drag callbacks every draggable in the editor shares; positions are in root coordinates. */
internal class FolderDragHandlers(
    val onStart: (payload: FolderDragPayload, rootPosition: Offset, lifted: Boolean) -> Unit,
    val onMove: (rootPosition: Offset) -> Unit,
    val onEnd: (velocity: Velocity, travel: Offset) -> Unit,
    val onCancel: () -> Unit,
)
