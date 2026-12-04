package dev.glasscast.app.launcher.state

import android.graphics.Rect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import dev.glasscast.app.core.icons.GestureSlot

/**
 * Window bounds of each Home folder tile, published per package so app launch/return animations
 * originate from the tile the app was actually launched from.
 */
@Stable
class HomeIconBounds {
    private val slotBounds = mutableStateMapOf<Int, Rect>()
    private val launchSlots = mutableMapOf<String, Int>()

    fun report(slotIndex: Int, bounds: Rect) {
        slotBounds[slotIndex] = bounds
    }

    /** Reads the state map, so calling it during composition re-publishes when any tile moves. */
    fun snapshot(): Map<Int, Rect> = slotBounds.toMap()

    /** Remembers which tile launched [packageName] when [bounds] belong to one; returns whether it did. */
    fun noteLaunch(packageName: String, bounds: Rect?): Boolean {
        val origin = slotBounds.entries.firstOrNull { it.value == bounds }?.key ?: return false
        launchSlots[packageName] = origin
        return true
    }

    fun byPackage(visible: Map<Int, Rect>, slots: List<GestureSlot>, slotCount: Int): Map<String, Rect> {
        val boundsByPackage = mutableMapOf<String, Rect>()
        slots.take(slotCount).forEach { slot ->
            val bounds = visible[slot.index]?.takeUnless { it.isEmpty } ?: return@forEach
            slot.allPackages().forEach { pkg ->
                if (pkg !in boundsByPackage || launchSlots[pkg] == slot.index) boundsByPackage[pkg] = bounds
            }
        }
        return boundsByPackage
    }
}
