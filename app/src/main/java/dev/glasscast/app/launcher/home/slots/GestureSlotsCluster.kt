package dev.glasscast.app.launcher.home.slots

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Folder
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.special.SpecialGestureItem
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.roundToInt

private val DimInSpec = tween<Float>(durationMillis = 140, easing = FastOutSlowInEasing)
private val DimOutSpec = tween<Float>(durationMillis = 220, easing = LinearOutSlowInEasing)

/**
 * Folder grid. In normal mode each cell is a [GestureSlotTile]; in edit mode cells are selectable
 * and can be dragged onto each other to swap, with a floating ghost following the pointer.
 */
@Composable
internal fun GestureSlotsCluster(
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    slotIconFor: (GestureSlot) -> ImageVector?,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    overlayBounds: ComposeRect,
    editingSlotIndex: Int?,
    onSelectEditSlot: (Int) -> Unit,
    onSwapSlots: (Int, Int) -> Unit,
    onLaunch: (LaunchableApp, Rect?) -> Unit,
    onEditSlot: (Int) -> Unit,
    onReportSlotBounds: (Int, GestureSlot, Rect) -> Unit,
    onDrag: (SlotDrag?) -> Unit,
    activeDragSlotIndex: Int? = null,
    gridModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
) {
    val isEditing = editingSlotIndex != null
    val haptic = LocalHapticFeedback.current
    var clusterOrigin by remember { mutableStateOf(Offset.Zero) }
    val slotRects = remember(gridPreset) { mutableStateMapOf<Int, ComposeRect>() }
    var draggingSlotIndex by remember(isEditing, gridPreset) { mutableStateOf<Int?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredSwapIndex by remember { mutableStateOf<Int?>(null) }
    val swapCallback by rememberUpdatedState(onSwapSlots)
    val selectCallback by rememberUpdatedState(onSelectEditSlot)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { clusterOrigin = it.positionInRoot() },
        contentAlignment = Alignment.Center,
    ) {
        val columns = gridPreset.columns
        val clusterWidth = maxWidth * 0.78f
        val gap = 14.dp
        val cellSize = ((clusterWidth - gap * (columns - 1)) / columns).coerceIn(46.dp, 64.dp)
        val iconSize = (cellSize * 0.68f).coerceIn(30.dp, 46.dp)
        Box(gridModifier) {
            val selected = editingSlotIndex
            if (selected != null && selected < gridPreset.slotCount) {
                // One selection pill that glides between folders as the edited one changes.
                val pillCol by animateFloatAsState((selected % columns).toFloat(), Motion.Snappy, label = "editPillX")
                val pillRow by animateFloatAsState((selected / columns).toFloat(), Motion.Snappy, label = "editPillY")
                Box(
                    Modifier
                        .offset {
                            val pitch = (cellSize + gap).toPx()
                            IntOffset((pillCol * pitch).roundToInt(), (pillRow * pitch).roundToInt())
                        }
                        .size(cellSize)
                        .tintWash(GlassShapes.Tile, 0.9f),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                repeat(gridPreset.rows) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(columns) { column ->
                            val index = row * columns + column
                            val slot = slots.getOrNull(index) ?: GestureSlot(index)
                            val isSelectedEdit = editingSlotIndex == index
                            val isHoveredSwap = hoveredSwapIndex == index && draggingSlotIndex != null && draggingSlotIndex != index
                            val isBeingDragged = draggingSlotIndex == index
                            val primary = slot.primaryPackage?.let(appsByPackage::get)
                            val isFolder = slot.hasDirectionalApps() || slot.iconId != null
                            val resolvedIcon = slotIconFor(slot) ?: if (isFolder) PhosphorIcons.Regular.Folder
                                else primary?.let(iconFor) ?: PhosphorIcons.Regular.Folder
                            val resolvedBitmap = if (isFolder) null else primary?.icon
                            // Live drag: siblings recede, the dragged folder hands off to the preview's center pill.
                            val dimTarget = when (activeDragSlotIndex) {
                                null -> 1f
                                index -> 0f
                                else -> 0.14f
                            }
                            val dimAlpha by animateFloatAsState(
                                targetValue = if (isEditing) 1f else dimTarget,
                                animationSpec = if (dimTarget < 1f) DimInSpec else DimOutSpec,
                                label = "folderDim",
                            )

                            if (isEditing) {
                                var tileOrigin by remember { mutableStateOf(Offset.Zero) }
                                val cellDecoration = when {
                                    isHoveredSwap -> Modifier.tintWash(GlassShapes.Tile, 1.15f)
                                    isSelectedEdit -> Modifier
                                    else -> Modifier.hairline(GlassShapes.Tile, 0.12f)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(cellSize)
                                        .onGloballyPositioned {
                                            tileOrigin = it.positionInRoot()
                                            slotRects[index] = it.boundsInRoot()
                                        }
                                        .then(cellDecoration)
                                        .graphicsLayer { alpha = if (isBeingDragged) 0.28f else 1f }
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectCallback(index)
                                        }
                                        .pointerInput(index, slot.isEmpty && slot.iconId == null) {
                                            detectDragGestures(
                                                onDragStart = { localOffset ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggingSlotIndex = index
                                                    dragPointerRoot = tileOrigin + localOffset
                                                    hoveredSwapIndex = index
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val rootPt = tileOrigin + change.position
                                                    dragPointerRoot = rootPt
                                                    val hit = slotRects.entries.firstOrNull { it.value.contains(rootPt) }?.key
                                                    if (hit != hoveredSwapIndex) {
                                                        hoveredSwapIndex = hit
                                                        if (hit != null && hit != index) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    val from = draggingSlotIndex
                                                    val to = hoveredSwapIndex
                                                    draggingSlotIndex = null
                                                    hoveredSwapIndex = null
                                                    if (from != null && to != null && from != to) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        swapCallback(from, to)
                                                        selectCallback(to)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggingSlotIndex = null
                                                    hoveredSwapIndex = null
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (slot.isEmpty && slot.iconId == null) {
                                        Box(
                                            Modifier.size(8.dp)
                                                .background(
                                                    if (isSelectedEdit) LocalGlassTint.current.color else GlassColors.TextPrimary.copy(alpha = 0.34f),
                                                    CircleShape,
                                                ),
                                        )
                                    } else {
                                        LauncherAppIcon(
                                            bitmap = resolvedBitmap,
                                            fallback = resolvedIcon,
                                            modifier = Modifier.size(if (isFolder) iconSize * 0.78f else iconSize),
                                            tint = if (isSelectedEdit) LocalGlassTint.current.color else GlassColors.TextPrimary,
                                        )
                                    }
                                }
                            } else if (slot.isEmpty && slot.iconId == null) {
                                Box(
                                    Modifier.size(cellSize)
                                        .graphicsLayer { alpha = dimAlpha }
                                        .clickable(onClickLabel = "Edit folder") { onEditSlot(index) }
                                        .semantics { contentDescription = "Empty folder #${index + 1}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier.size(8.dp)
                                            .background(GlassColors.TextPrimary.copy(alpha = 0.34f), CircleShape),
                                    )
                                }
                            } else {
                                GestureSlotTile(
                                    slot = slot,
                                    label = if (isFolder) "Folder #${index + 1}" else primary?.label ?: "Folder #${index + 1}",
                                    icon = resolvedIcon,
                                    bitmap = resolvedBitmap,
                                    isFolder = isFolder,
                                    cellSize = cellSize,
                                    iconSize = iconSize,
                                    overlayBounds = overlayBounds,
                                    specialItemsFor = specialItemsFor,
                                    onDrag = onDrag,
                                    onLaunch = { pkg, bounds ->
                                        pkg?.let(appsByPackage::get)?.let { onLaunch(it, bounds) }
                                    },
                                    onEdit = { onEditSlot(index) },
                                    onReportBounds = { onReportSlotBounds(index, slot, it) },
                                    modifier = Modifier.graphicsLayer { alpha = dimAlpha },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating dragged folder ghost while reordering in inline edit mode.
        val draggedIdx = draggingSlotIndex
        if (isEditing && draggedIdx != null) {
            val draggedSlot = slots.getOrNull(draggedIdx) ?: GestureSlot(draggedIdx)
            val primary = draggedSlot.primaryPackage?.let(appsByPackage::get)
            val isFolder = draggedSlot.hasDirectionalApps() || draggedSlot.iconId != null
            val ghostIcon = slotIconFor(draggedSlot) ?: if (isFolder) PhosphorIcons.Regular.Folder
                else primary?.let(iconFor) ?: PhosphorIcons.Regular.Folder
            val ghostBitmap = if (isFolder) null else primary?.icon
            val localOffset = dragPointerRoot - clusterOrigin
            val halfPx = with(LocalDensity.current) { (cellSize / 2).toPx() }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (localOffset.x - halfPx).roundToInt(),
                            (localOffset.y - halfPx).roundToInt(),
                        )
                    }
                    .size(cellSize)
                    .tintWash(GlassShapes.Tile, 1.15f),
                contentAlignment = Alignment.Center,
            ) {
                if (draggedSlot.isEmpty && draggedSlot.iconId == null) {
                    Box(Modifier.size(8.dp).background(LocalGlassTint.current.color, CircleShape))
                } else {
                    LauncherAppIcon(
                        bitmap = ghostBitmap,
                        fallback = ghostIcon,
                        modifier = Modifier.size(if (isFolder) iconSize * 0.78f else iconSize),
                        tint = LocalGlassTint.current.color,
                    )
                }
            }
        }
    }
}
