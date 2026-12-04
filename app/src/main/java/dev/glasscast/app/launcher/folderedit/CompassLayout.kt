package dev.glasscast.app.launcher.folderedit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.glasscast.app.core.icons.SlotDirection
import kotlin.math.max
import kotlin.math.min

/** Sizes of the spatial compass, in dp. */
internal object CompassMetrics {
    const val CompactIcon = 36f
    const val CompactStep = 15f
    const val TightStep = 7f
    const val SideGap = 70f
    const val RingSize = 44f
    const val RingArrow = 20f
    const val CueArrow = 14f
    const val SpecialCell = 40f

    const val CenterIcon = 46f
    const val CenterFocusIcon = 54f
    const val CenterLabelWidth = 88f
    const val CenterLabelHeight = 16f
    const val CenterLabelGap = 4f

    const val ArmIcon = 50f
    const val ArmPitch = 58f
    const val MinArmPitch = 46f
    const val ArmGap = 72f
    const val BadgeLong = 236f
    const val BadgeShort = 56f
    const val CardWidth = 140f
    const val CardHeight = 104f

    const val PillPad = 6f
    const val EdgeMargin = 8f
    const val HitInflate = 10f
}

/** Unit vector pointing from the centre toward [this] side (zero for CENTER). */
internal val SlotDirection.outward: Offset
    get() = when (this) {
        SlotDirection.UP -> Offset(0f, -1f)
        SlotDirection.DOWN -> Offset(0f, 1f)
        SlotDirection.LEFT -> Offset(-1f, 0f)
        SlotDirection.RIGHT -> Offset(1f, 0f)
        SlotDirection.CENTER -> Offset.Zero
    }

internal val SlotDirection.isHorizontal: Boolean
    get() = this == SlotDirection.LEFT || this == SlotDirection.RIGHT

internal val SlotDirection.opposite: SlotDirection
    get() = when (this) {
        SlotDirection.UP -> SlotDirection.DOWN
        SlotDirection.DOWN -> SlotDirection.UP
        SlotDirection.LEFT -> SlotDirection.RIGHT
        SlotDirection.RIGHT -> SlotDirection.LEFT
        SlotDirection.CENTER -> SlotDirection.CENTER
    }

/**
 * Where one side of the compass draws its parts, relative to the compass centre (dp).
 * Unfocused sides are compact overlapping stacks; the focused side is an expanded arm.
 */
internal data class SideGeometry(
    val direction: SlotDirection,
    val expanded: Boolean,
    /** Centres of the chain's apps, step 1 (nearest the centre) first. */
    val appCenters: List<Offset>,
    val iconSize: Float,
    /** Distance between neighbouring app centres along the axis. */
    val pitch: Float,
    /** The `+` slot at the tip of an expanded arm with room left. */
    val addCenter: Offset?,
    val arrowCenter: Offset?,
    val arrowSize: Float,
    /** Empty unfocused side: the arrow sits inside a hairline ring so it reads as tappable. */
    val emptyRing: Boolean,
    /** Module icon (compact) or badge (expanded) centre. */
    val specialCenter: Offset?,
    val specialSize: Offset,
    /** Tint wash behind the focused side. */
    val pill: Rect?,
    /** Tap and drop target. */
    val hit: Rect,
)

internal data class CompassGeometry(
    /** Compass centre inside the stage (dp). */
    val center: Offset,
    val sides: Map<SlotDirection, SideGeometry>,
) {
    operator fun get(direction: SlotDirection): SideGeometry = sides.getValue(direction)
}

/**
 * Lays out the compass inside a [stageWidth] × [stageHeight] stage. The [selected] side expands
 * along its gesture axis and the whole compass pans away from it so the arm and its opposite stack
 * both fit; arms compress their pitch on short stages.
 */
internal fun compassGeometry(
    stageWidth: Float,
    stageHeight: Float,
    selected: SlotDirection,
    counts: Map<SlotDirection, Int>,
    specials: Set<SlotDirection>,
): CompassGeometry {
    fun count(direction: SlotDirection) = if (direction in specials) 0 else counts[direction] ?: 0
    fun compact(direction: SlotDirection, step: Float = CompassMetrics.CompactStep) =
        if (direction == SlotDirection.CENTER) {
            centerSide(count(direction), focused = selected == SlotDirection.CENTER)
        } else {
            compactSide(direction, count(direction), direction in specials, step)
        }

    val sides = SlotDirection.entries.associateWith { compact(it) }.toMutableMap()
    val center = if (selected == SlotDirection.CENTER) {
        Offset(stageWidth / 2f, stageHeight / 2f)
    } else {
        val axisLength = if (selected.isHorizontal) stageWidth else stageHeight
        val opposite = sides.getValue(selected.opposite)
        var arm = armSide(selected, count(selected), selected in specials, CompassMetrics.ArmPitch)
        fun need() = arm.reach() + opposite.reach() + 2 * CompassMetrics.EdgeMargin
        if (need() > axisLength) {
            val slots = arm.appCenters.size + (if (arm.addCenter != null) 1 else 0)
            if (slots > 1) {
                val pitch = max(CompassMetrics.MinArmPitch, CompassMetrics.ArmPitch - (need() - axisLength) / (slots - 1))
                arm = armSide(selected, count(selected), selected in specials, pitch)
            }
        }
        sides[selected] = arm
        // Centre arm + opposite stack along the axis; when they can't both fit the arm wins.
        val fromArmEdge = max(0f, (axisLength - need()) / 2f) + CompassMetrics.EdgeMargin + arm.reach()
        when (selected) {
            SlotDirection.UP -> Offset(stageWidth / 2f, fromArmEdge)
            SlotDirection.DOWN -> Offset(stageWidth / 2f, stageHeight - fromArmEdge)
            SlotDirection.LEFT -> Offset(fromArmEdge, stageHeight / 2f)
            else -> Offset(stageWidth - fromArmEdge, stageHeight / 2f)
        }
    }
    // Squeeze any compact stack that would run off the stage.
    for (direction in SlotDirection.entries) {
        if (direction == selected || direction == SlotDirection.CENTER) continue
        val room = when (direction) {
            SlotDirection.UP -> center.y
            SlotDirection.DOWN -> stageHeight - center.y
            SlotDirection.LEFT -> center.x
            else -> stageWidth - center.x
        } - CompassMetrics.EdgeMargin
        if (sides.getValue(direction).reach() > room) sides[direction] = compact(direction, CompassMetrics.TightStep)
    }
    return CompassGeometry(center, sides)
}

/** How far this side reaches from the centre along its own outward axis. */
internal fun SideGeometry.reach(): Float {
    val b = bounds()
    return when (direction) {
        SlotDirection.UP -> -b.top
        SlotDirection.DOWN -> b.bottom
        SlotDirection.LEFT -> -b.left
        SlotDirection.RIGHT -> b.right
        SlotDirection.CENTER -> max(max(-b.top, b.bottom), max(-b.left, b.right))
    }
}

private fun SideGeometry.bounds(): Rect {
    var rect: Rect? = pill
    fun add(center: Offset?, w: Float, h: Float = w) {
        if (center == null) return
        val r = Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f)
        rect = rect?.let { union(it, r) } ?: r
    }
    appCenters.forEach { add(it, iconSize) }
    add(addCenter, iconSize)
    add(arrowCenter, if (emptyRing) CompassMetrics.RingSize else arrowSize)
    add(specialCenter, specialSize.x, specialSize.y)
    return rect ?: Rect(Offset.Zero, 0f)
}

private fun union(a: Rect, b: Rect) =
    Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))

private fun centerSide(count: Int, focused: Boolean): SideGeometry {
    val icon = if (focused) CompassMetrics.CenterFocusIcon else CompassMetrics.CenterIcon
    val half = icon / 2f
    val pill = if (focused) {
        Rect(
            left = -CompassMetrics.CenterLabelWidth / 2f,
            top = -half - CompassMetrics.PillPad,
            right = CompassMetrics.CenterLabelWidth / 2f,
            bottom = half + CompassMetrics.CenterLabelGap + CompassMetrics.CenterLabelHeight + CompassMetrics.PillPad,
        )
    } else {
        null
    }
    return SideGeometry(
        direction = SlotDirection.CENTER,
        expanded = focused,
        appCenters = if (count > 0) listOf(Offset.Zero) else emptyList(),
        iconSize = icon,
        pitch = 0f,
        addCenter = if (focused && count == 0) Offset.Zero else null,
        arrowCenter = if (!focused && count == 0) Offset.Zero else null,
        arrowSize = CompassMetrics.RingArrow,
        emptyRing = !focused && count == 0,
        specialCenter = null,
        specialSize = Offset.Zero,
        pill = pill,
        hit = pill ?: Rect(Offset.Zero, half + 8f),
    )
}

private fun compactSide(direction: SlotDirection, count: Int, special: Boolean, step: Float): SideGeometry {
    val u = direction.outward
    val gap = CompassMetrics.SideGap
    val icon = CompassMetrics.CompactIcon
    val apps = List(count) { u * (gap + it * step) }
    val tipAlong = when {
        special -> gap + CompassMetrics.SpecialCell / 2f
        count > 0 -> gap + (count - 1) * step + icon / 2f
        else -> 0f
    }
    val empty = count == 0 && !special
    val side = SideGeometry(
        direction = direction,
        expanded = false,
        appCenters = apps,
        iconSize = icon,
        pitch = step,
        addCenter = null,
        arrowCenter = if (empty) u * gap else u * (tipAlong + 5f + CompassMetrics.CueArrow / 2f),
        arrowSize = if (empty) CompassMetrics.RingArrow else CompassMetrics.CueArrow,
        emptyRing = empty,
        specialCenter = if (special) u * gap else null,
        specialSize = Offset(CompassMetrics.SpecialCell, CompassMetrics.SpecialCell),
        pill = null,
        hit = Rect.Zero,
    )
    return side.copy(hit = side.bounds().inflate(CompassMetrics.HitInflate))
}

private fun armSide(direction: SlotDirection, count: Int, special: Boolean, pitch: Float): SideGeometry {
    val u = direction.outward
    val gap = CompassMetrics.ArmGap
    val icon = min(CompassMetrics.ArmIcon, pitch - 8f)
    val near = gap - CompassMetrics.ArmIcon / 2f
    val pad = CompassMetrics.PillPad
    val cue = CompassMetrics.CueArrow
    if (special) {
        val along = if (direction.isHorizontal) CompassMetrics.CardWidth else CompassMetrics.BadgeShort
        // Vertical arms get a wide row badge; horizontal arms a compact card that fits beside the centre.
        val size = if (direction.isHorizontal) {
            Offset(CompassMetrics.CardWidth, CompassMetrics.CardHeight)
        } else {
            Offset(CompassMetrics.BadgeLong, CompassMetrics.BadgeShort)
        }
        val badge = u * (near + along / 2f)
        val pill = Rect(badge.x - size.x / 2f, badge.y - size.y / 2f, badge.x + size.x / 2f, badge.y + size.y / 2f)
        return SideGeometry(
            direction = direction,
            expanded = true,
            appCenters = emptyList(),
            iconSize = icon,
            pitch = pitch,
            addCenter = null,
            arrowCenter = u * (near + along + 6f + cue / 2f),
            arrowSize = cue,
            emptyRing = false,
            specialCenter = badge,
            specialSize = size,
            pill = pill,
            hit = pill.inflate(4f),
        )
    }
    val apps = List(count) { u * (gap + it * pitch) }
    val add = if (count < direction.maxApps) u * (gap + count * pitch) else null
    val lastAlong = gap + (if (add != null) count else count - 1) * pitch
    val arrowAlong = lastAlong + icon / 2f + 4f + cue / 2f
    val farAlong = arrowAlong + cue / 2f + pad
    val nearAlong = gap - icon / 2f - pad
    val halfWidth = icon / 2f + pad
    val pill = when (direction) {
        SlotDirection.UP -> Rect(-halfWidth, -farAlong, halfWidth, -nearAlong)
        SlotDirection.DOWN -> Rect(-halfWidth, nearAlong, halfWidth, farAlong)
        SlotDirection.LEFT -> Rect(-farAlong, -halfWidth, -nearAlong, halfWidth)
        else -> Rect(nearAlong, -halfWidth, farAlong, halfWidth)
    }
    return SideGeometry(
        direction = direction,
        expanded = true,
        appCenters = apps,
        iconSize = icon,
        pitch = pitch,
        addCenter = add,
        arrowCenter = u * arrowAlong,
        arrowSize = cue,
        emptyRing = false,
        specialCenter = null,
        specialSize = Offset.Zero,
        pill = pill,
        hit = pill.inflate(4f),
    )
}
