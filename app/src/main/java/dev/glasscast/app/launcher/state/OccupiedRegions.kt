package dev.glasscast.app.launcher.state

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Named rects (root coordinates) of Home content that owns its own touches, so the empty-space
 * long-press never arms on top of the calendar, the folder cluster or the search hint.
 */
@Stable
class OccupiedRegions {
    private val rects = mutableStateMapOf<String, Rect>()

    fun register(key: String, rect: Rect) {
        if (rects[key] != rect) rects[key] = rect
    }

    fun clear(key: String) {
        rects.remove(key)
    }

    fun contains(point: Offset): Boolean = rects.values.any { it.contains(point) }
}

/** Registers this node's root bounds, grown by [inflate], under [key] while it is composed. */
internal fun Modifier.occupies(regions: OccupiedRegions, key: String, inflate: Dp = 0.dp): Modifier = composed {
    val inflatePx = with(LocalDensity.current) { inflate.toPx() }
    DisposableEffect(regions, key) {
        onDispose { regions.clear(key) }
    }
    onGloballyPositioned { regions.register(key, it.boundsInRoot().inflate(inflatePx)) }
}
