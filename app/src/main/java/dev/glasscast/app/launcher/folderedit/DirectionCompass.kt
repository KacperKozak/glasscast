package dev.glasscast.app.launcher.folderedit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowDown
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.ArrowUp
import com.adamglin.phosphoricons.regular.HandTap
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.gestures.longPressDragInRoot
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.abs
import kotlin.math.roundToInt

private val RailCellWidth = 56.dp
private val RailHeight = 36.dp
private val RowIcon = 36.dp

internal fun directionGlyph(direction: SlotDirection): ImageVector = when (direction) {
    SlotDirection.LEFT -> PhosphorIcons.Regular.ArrowLeft
    SlotDirection.RIGHT -> PhosphorIcons.Regular.ArrowRight
    SlotDirection.UP -> PhosphorIcons.Regular.ArrowUp
    SlotDirection.DOWN -> PhosphorIcons.Regular.ArrowDown
    SlotDirection.CENTER -> PhosphorIcons.Regular.HandTap
}

internal fun directionSpoken(direction: SlotDirection): String = when (direction) {
    SlotDirection.CENTER -> "Tap"
    else -> "Swipe ${direction.label.lowercase()}"
}

private val RailOrder = listOf(
    SlotDirection.LEFT,
    SlotDirection.UP,
    SlotDirection.CENTER,
    SlotDirection.DOWN,
    SlotDirection.RIGHT,
)

/** Callbacks the compass raises; the editor turns them into store writes. */
internal class CompassActions(
    val onSelect: (SlotDirection) -> Unit,
    val onReorder: (direction: SlotDirection, from: Int, to: Int) -> Unit,
    val onRemove: (direction: SlotDirection, packageName: String, index: Int) -> Unit,
    val onClearDirection: (SlotDirection) -> Unit,
    val onRequestPermission: (SpecialDirectionType) -> Unit,
    val onAddApp: () -> Unit,
)

/** Everything the compass reads to draw one folder. */
internal class CompassModel(
    val slot: GestureSlot,
    val state: FolderEditState,
    val drag: FolderDragState,
    val appsByPackage: Map<String, LaunchableApp>,
    val iconFor: (LaunchableApp) -> ImageVector,
    val hasSpecialPermission: (SpecialDirectionType) -> Boolean,
    val handlers: FolderDragHandlers,
    val actions: CompassActions,
)

/**
 * The folder's five gestures as one spatial compass filling the stage. Unfocused sides show their
 * chain as a tight overlapping stack along the gesture axis; the focused side expands in place and
 * the whole compass pans away from it. While the keyboard is up it collapses into a glyph rail plus
 * a compact row of the focused side, so the search field and tray stay visible.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectionCompass(model: CompassModel, active: Boolean, modifier: Modifier = Modifier) {
    val imeVisible = WindowInsets.isImeVisible
    AnimatedContent(
        targetState = imeVisible,
        modifier = modifier.fillMaxSize(),
        transitionSpec = { fadeIn(Motion.FadeIn) togetherWith fadeOut(Motion.FadeOut) },
        label = "compassMode",
    ) { rail ->
        val shown = active && transition.targetState == EnterExitState.Visible
        if (rail) CompactCompass(model, shown) else SpatialCompass(model, shown)
    }
}

@Composable
private fun SpatialCompass(model: CompassModel, active: Boolean) {
    val drag = model.drag
    val slot = model.slot
    val selected = model.state.selectedDirection
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val chains = SlotDirection.entries.associateWith { drag.chainFor(slot, it) }
        val specials = SlotDirection.entries.filter { slot.specialFor(it) != null }.toSet()
        val counts = chains.mapValues { it.value.size }
        val width = maxWidth.value
        val height = maxHeight.value
        val geo = remember(width, height, selected, counts, specials) {
            compassGeometry(width, height, selected, counts, specials)
        }
        val center = animateOffsetAsState(geo.center, Motion.SettlePoint, label = "compassPan")
        val origin = remember { RootOrigin() }

        fun publish() {
            if (!active) return
            fun toRoot(p: Offset) = origin.value + (geo.center + p) * density
            fun toRoot(r: Rect) = Rect(toRoot(r.topLeft), toRoot(r.bottomRight))
            drag.sideRects.clear()
            geo.sides.forEach { (direction, side) -> drag.sideRects[direction] = toRoot(side.hit) }
            val focused = geo[selected]
            drag.arm = ArmTarget(
                direction = selected,
                origin = toRoot(Offset.Zero),
                axis = selected.outward,
                slots = focused.appCenters.map(::toRoot),
                rect = toRoot(focused.pill ?: focused.hit),
            )
        }
        SideEffect { publish() }

        val shake = remember { Animatable(0f) }
        LaunchedEffect(model.state.rejectShakeKey) {
            if (model.state.rejectShakeKey == 0) return@LaunchedEffect
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 240
                    6f at 40
                    -6f at 100
                    4f at 160
                    -2f at 210
                },
            )
        }
        val shakeNudge = { IntOffset((shake.value * density).roundToInt(), 0) }

        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    origin.value = it.positionInRoot()
                    publish()
                },
        ) {
            FocusPill(geo, selected, center, shakeNudge)
            HoverPill(geo, drag.hoveredDirection, center)
            SlotDirection.entries.forEach { direction ->
                key(direction) {
                    CompassSide(model, geo[direction], chains.getValue(direction), center, shakeNudge)
                }
            }
            InsertMarker(model, geo[selected], center)
        }
    }
}

private class RootOrigin {
    var value: Offset = Offset.Zero
}

/** Tint wash that glides between the focused side's shapes. */
@Composable
private fun FocusPill(geo: CompassGeometry, selected: SlotDirection, center: State<Offset>, nudge: () -> IntOffset) {
    val target = geo[selected].pill ?: geo[selected].hit
    val rect by animateValueAsState(target, Rect.VectorConverter, Motion.SettleRect, label = "focusPill")
    Box(
        Modifier
            .placeRect({ rect + center.value }, nudge)
            .tintWash(ArmShape, 0.9f),
    )
}

/** Brighter wash over the side a drag would drop onto. */
@Composable
private fun HoverPill(geo: CompassGeometry, hovered: SlotDirection?, center: State<Offset>) {
    val last = remember { arrayOf(SlotDirection.CENTER) }
    if (hovered != null) last[0] = hovered
    val alpha by animateFloatAsState(if (hovered != null) 1f else 0f, Motion.Snappy, label = "hoverAlpha")
    val rect by animateValueAsState(geo[last[0]].hit, Rect.VectorConverter, Motion.SettleRect, label = "hoverPill")
    if (alpha <= 0f) return
    Box(
        Modifier
            .placeRect({ rect + center.value })
            .graphicsLayer { this.alpha = alpha }
            .tintWash(ArmShape, 1.3f),
    )
}

@Composable
private fun CompassSide(
    model: CompassModel,
    side: SideGeometry,
    chain: List<String>,
    center: State<Offset>,
    shakeNudge: () -> IntOffset,
) {
    val direction = side.direction
    val state = model.state
    val drag = model.drag
    val focused = state.selectedDirection == direction
    val special = model.slot.specialFor(direction)
    val hovered = drag.hoveredDirection == direction
    val nudge = if (focused) shakeNudge else ({ IntOffset.Zero })
    val summary = when {
        special != null -> special.label
        chain.isEmpty() -> "empty"
        else -> chain.joinToString { model.appsByPackage[it]?.label ?: "Not installed" }
    }

    // Tap target under the side's parts: selecting is the only tap on an unfocused side.
    if (!focused) {
        val hit by animateValueAsState(side.hit, Rect.VectorConverter, Motion.SettleRect, label = "sideHit")
        Box(
            Modifier
                .placeRect({ hit + center.value })
                .clip(ArmShape)
                .clickable(role = Role.Tab) { model.actions.onSelect(direction) }
                .semantics {
                    contentDescription = "${directionSpoken(direction)}: $summary"
                    selected = false
                },
        )
    }

    side.arrowCenter?.let { arrow ->
        PlacedPart(side.arrowSize, arrow, center, nudge, z = 1f) {
            DirectionMarker(directionGlyph(direction), ring = side.emptyRing, focused = focused, hovered = hovered)
        }
    }

    if (special != null && side.specialCenter != null) {
        if (side.expanded) {
            val rel by animateOffsetAsState(side.specialCenter, Motion.SettlePoint, label = "badge")
            val size = side.specialSize
            Box(
                Modifier
                    .zIndex(3f)
                    .placeRect(
                        { Rect(center.value + rel - size / 2f, center.value + rel + size / 2f) },
                        nudge,
                    )
                    .semantics { contentDescription = "${directionSpoken(direction)}: ${special.label}" },
            ) {
                SpecialBadge(
                    special = special,
                    wide = !direction.isHorizontal,
                    hasPermission = model.hasSpecialPermission(special),
                    onAllow = { model.actions.onRequestPermission(special) },
                    onClear = { model.actions.onClearDirection(direction) },
                )
            }
        } else {
            PlacedPart(side.specialSize.x, side.specialCenter, center, nudge, z = 2f) { CompactSpecial(special) }
        }
    }

    side.addCenter?.let { add ->
        val trayHover = (drag.payload as? FolderDragPayload.TrayApp) != null &&
            drag.hoveredInsertIndex == chain.size
        PlacedPart(side.iconSize, add, center, nudge, z = 2f) {
            if (direction == SlotDirection.CENTER) {
                AddTip(highlighted = hovered, onClick = model.actions.onAddApp)
            } else {
                AddTip(highlighted = trayHover, onClick = model.actions.onAddApp)
            }
        }
    }

    if (special == null) {
        chain.forEachIndexed { index, pkg ->
            if (index < side.appCenters.size) {
                key(pkg) { ChainApp(model, side, index, pkg, chain.size, center, nudge) }
            }
        }
    }

    if (direction == SlotDirection.CENTER && side.expanded) {
        val label = chain.firstOrNull()?.let { model.appsByPackage[it]?.label ?: "Not installed" } ?: "Tap"
        val top = side.iconSize / 2f + CompassMetrics.CenterLabelGap
        val rect = Rect(
            -CompassMetrics.CenterLabelWidth / 2f + CompassMetrics.PillPad,
            top,
            CompassMetrics.CenterLabelWidth / 2f - CompassMetrics.PillPad,
            top + CompassMetrics.CenterLabelHeight,
        )
        Box(Modifier.placeRect({ rect + center.value }, nudge)) { CenterLabel(label) }
    }
}

/** A square part of a side that glides (Settle) to its spot whenever the compass re-lays out. */
@Composable
private fun PlacedPart(
    size: Float,
    rel: Offset,
    center: State<Offset>,
    nudge: () -> IntOffset,
    z: Float,
    content: @Composable () -> Unit,
) {
    val relAnim by animateOffsetAsState(rel, Motion.SettlePoint, label = "partPos")
    val sizeAnim by animateFloatAsState(size, Motion.Settle, label = "partSize")
    Box(Modifier.zIndex(z).placeCentered({ sizeAnim }, { center.value + relAnim }, nudge)) { content() }
}

@Composable
private fun ChainApp(
    model: CompassModel,
    side: SideGeometry,
    index: Int,
    packageName: String,
    count: Int,
    center: State<Offset>,
    nudge: () -> IntOffset,
) {
    val drag = model.drag
    val direction = side.direction
    val density = LocalDensity.current.density
    val app = model.appsByPackage[packageName]
    val interactive = side.expanded

    val relAnim by animateOffsetAsState(side.appCenters[index], Motion.SettlePoint, label = "appPos")
    val sizeAnim by animateFloatAsState(side.iconSize, Motion.Settle, label = "appSize")
    val appear = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, Motion.Lift) }

    val lifted = drag.payload as? FolderDragPayload.ArmApp
    val isDragged = lifted != null && lifted.direction == direction && lifted.packageName == packageName
    val target = drag.hoveredInsertIndex
    val steps = when {
        lifted == null || isDragged || lifted.direction != direction || target == null -> 0
        lifted.index < target && index in (lifted.index + 1)..target -> -1
        lifted.index > target && index in target until lifted.index -> 1
        else -> 0
    }
    val shiftPx = direction.outward * (steps * side.pitch * density)
    val shift by animateIntOffsetAsState(
        IntOffset(shiftPx.x.roundToInt(), shiftPx.y.roundToInt()),
        Motion.Reorder,
        label = "appShift",
    )
    val label = app?.label ?: "Not installed"
    val isCenter = direction == SlotDirection.CENTER

    Box(
        Modifier
            // Step 1 sits on top of a compact stack; the focused arm floats above everything.
            .zIndex(if (interactive) 20f else 10f - index)
            .placeCentered(
                size = { sizeAnim },
                center = { center.value + relAnim },
                // Siblings glide aside while dragging; on drop the new order lands in place, so snap home.
                nudge = { nudge() + if (drag.isDragging) shift else IntOffset.Zero },
            )
            .graphicsLayer {
                alpha = if (isDragged) 0f else 1f
                scaleX = appear.value
                scaleY = appear.value
            }
            .then(if (interactive) Modifier.armDrag(model, direction, index, packageName, count, label) else Modifier),
    ) {
        AppGlyph(app, model.iconFor)
        if (isCenter && interactive && drag.hoveredDirection == SlotDirection.CENTER) {
            Box(Modifier.fillMaxSize().tintWash(GlassShapes.Tile, 1.2f))
        }
    }
}

/** Accessibility actions plus hold-to-drag; a quick pull across the arm starts at once so it can be flicked off. */
private fun Modifier.armDrag(
    model: CompassModel,
    direction: SlotDirection,
    index: Int,
    packageName: String,
    count: Int,
    label: String,
): Modifier {
    val actions = model.actions
    val isCenter = direction == SlotDirection.CENTER
    return semantics {
        contentDescription = if (isCenter) "$label, tap app" else "$label, step ${index + 1} of $count"
        customActions = buildList {
            if (!isCenter && index > 0) {
                add(CustomAccessibilityAction("Move closer") { actions.onReorder(direction, index, index - 1); true })
            }
            if (!isCenter && index < count - 1) {
                add(CustomAccessibilityAction("Move further") { actions.onReorder(direction, index, index + 1); true })
            }
            add(CustomAccessibilityAction("Remove") { actions.onRemove(direction, packageName, index); true })
        }
    }.longPressDragInRoot(
        key = "$direction/$packageName/$index",
        startEarly = { delta ->
            if (direction.isHorizontal || isCenter) delta.y > 0f && delta.y > abs(delta.x) else abs(delta.x) > abs(delta.y)
        },
        onStart = { position, held ->
            model.handlers.onStart(FolderDragPayload.ArmApp(direction, index, packageName), position, held)
        },
        onMove = model.handlers.onMove,
        onEnd = model.handlers.onEnd,
        onCancel = model.handlers.onCancel,
    )
}

/** 2dp tint line across the focused arm where a dragged tray app would be inserted. */
@Composable
private fun InsertMarker(model: CompassModel, side: SideGeometry, center: State<Offset>) {
    val drag = model.drag
    val gap = drag.hoveredInsertIndex?.takeIf { drag.payload is FolderDragPayload.TrayApp } ?: return
    val apps = side.appCenters
    if (!side.expanded || apps.isEmpty() || side.direction == SlotDirection.CENTER) return
    val u = side.direction.outward
    val at = when (gap) {
        0 -> apps.first() - u * (side.pitch / 2f)
        apps.size -> apps.last() + u * (side.pitch / 2f)
        else -> (apps[gap - 1] + apps[gap]) / 2f
    }
    val long = side.iconSize
    val rect = if (side.direction.isHorizontal) {
        Rect(at.x - 1f, at.y - long / 2f, at.x + 1f, at.y + long / 2f)
    } else {
        Rect(at.x - long / 2f, at.y - 1f, at.x + long / 2f, at.y + 1f)
    }
    Box(Modifier.zIndex(30f).placeRect({ rect + center.value })) { InsertLine() }
}

/** Keyboard-up layout: a 36dp glyph rail plus a compact row of the focused side. */
@Composable
private fun CompactCompass(model: CompassModel, active: Boolean) {
    val drag = model.drag
    SideEffect { if (active) drag.arm = null }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DirectionRail(model, active)
        FocusedRow(model)
    }
}

@Composable
private fun FocusedRow(model: CompassModel) {
    val direction = model.state.selectedDirection
    val special = model.slot.specialFor(direction)
    val chain = model.drag.chainFor(model.slot, direction)
    Row(
        Modifier.fillMaxWidth().height(RowIcon + 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            special != null -> Text(special.label, color = GlassColors.TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            chain.isEmpty() -> Text("Pick an app to add", color = GlassColors.TextSubtle, fontSize = 13.sp, maxLines = 1)
            else -> chain.forEach { pkg ->
                Box(Modifier.size(RowIcon)) { AppGlyph(model.appsByPackage[pkg], model.iconFor) }
            }
        }
    }
}

@Composable
private fun DirectionRail(model: CompassModel, active: Boolean) {
    val tint = LocalGlassTint.current.color
    val drag = model.drag
    val selected = model.state.selectedDirection
    val pillIndex by animateFloatAsState(RailOrder.indexOf(selected).toFloat(), Motion.Snappy, label = "railPill")
    Box(Modifier.size(RailCellWidth * RailOrder.size, RailHeight)) {
        Box(
            Modifier
                .offset { IntOffset((pillIndex * RailCellWidth.toPx()).roundToInt(), 0) }
                .size(RailCellWidth, RailHeight)
                .tintWash(GlassShapes.Pill, 0.9f),
        )
        Row {
            RailOrder.forEach { direction ->
                val isSelected = direction == selected
                val hovered = drag.hoveredDirection == direction
                val filled = model.slot.specialFor(direction) != null || drag.chainFor(model.slot, direction).isNotEmpty()
                Box(
                    Modifier
                        .size(RailCellWidth, RailHeight)
                        .onGloballyPositioned { if (active) drag.sideRects[direction] = it.boundsInRoot() }
                        .clip(CircleShape)
                        .then(if (hovered) Modifier.tintWash(GlassShapes.Pill, 1.2f) else Modifier)
                        .clickable(role = Role.Tab) { model.actions.onSelect(direction) }
                        .semantics {
                            contentDescription = directionSpoken(direction)
                            this.selected = isSelected
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        directionGlyph(direction),
                        contentDescription = null,
                        tint = if (isSelected || hovered) tint else GlassColors.TextMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { alpha = if (filled || isSelected) 1f else 0.6f },
                    )
                }
            }
        }
    }
}
