package dev.glasscast.app.launcher.folderedit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowDown
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.ArrowUp
import com.adamglin.phosphoricons.regular.HandTap
import com.adamglin.phosphoricons.regular.Question
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.launcher.special.specialDirectionIcon
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.roundToInt

private val CellWidth = 72.dp
private val CellHeight = 64.dp
private val RailCellWidth = 56.dp
private val RailHeight = 36.dp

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

/** Column / row of each direction in the 3×3 cross. */
private fun crossCell(direction: SlotDirection): Pair<Int, Int> = when (direction) {
    SlotDirection.UP -> 1 to 0
    SlotDirection.LEFT -> 0 to 1
    SlotDirection.CENTER -> 1 to 1
    SlotDirection.RIGHT -> 2 to 1
    SlotDirection.DOWN -> 1 to 2
}

private val RailOrder = listOf(
    SlotDirection.LEFT,
    SlotDirection.UP,
    SlotDirection.CENTER,
    SlotDirection.DOWN,
    SlotDirection.RIGHT,
)

/**
 * Borderless 5-way cross of the folder's directions with a single gliding selection pill. While the
 * keyboard is up it collapses into a 36dp rail of direction glyphs so the strip and tray stay visible.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectionCompass(
    slot: GestureSlot,
    selected: SlotDirection,
    drag: FolderDragState,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    onSelect: (SlotDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val imeVisible = WindowInsets.isImeVisible
    AnimatedContent(
        targetState = imeVisible,
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            fadeIn(Motion.FadeIn) togetherWith fadeOut(Motion.FadeOut) using
                SizeTransform(clip = false) { _, _ -> Motion.SettleSize }
        },
        label = "compassRail",
    ) { rail ->
        val active = transition.targetState == EnterExitState.Visible
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (rail) {
                DirectionRail(slot, selected, drag, active, onSelect)
            } else {
                CompassCross(slot, selected, drag, active, appsByPackage, iconFor, onSelect)
            }
        }
    }
}

@Composable
private fun CompassCross(
    slot: GestureSlot,
    selected: SlotDirection,
    drag: FolderDragState,
    active: Boolean,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    onSelect: (SlotDirection) -> Unit,
) {
    val (selCol, selRow) = crossCell(selected)
    val pillCol by animateFloatAsState(selCol.toFloat(), Motion.Snappy, label = "compassPillX")
    val pillRow by animateFloatAsState(selRow.toFloat(), Motion.Snappy, label = "compassPillY")
    Box(Modifier.size(CellWidth * 3, CellHeight * 3)) {
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (pillCol * CellWidth.toPx()).roundToInt(),
                        (pillRow * CellHeight.toPx()).roundToInt(),
                    )
                }
                .size(CellWidth, CellHeight)
                .tintWash(GlassShapes.Tile, 0.9f),
        )
        SlotDirection.entries.forEach { direction ->
            val (col, row) = crossCell(direction)
            CompassCell(
                slot = slot,
                direction = direction,
                chain = drag.chainFor(slot, direction),
                isSelected = direction == selected,
                isHovered = drag.hoveredDirection == direction,
                appsByPackage = appsByPackage,
                iconFor = iconFor,
                onSelect = { onSelect(direction) },
                modifier = Modifier
                    .offset(CellWidth * col, CellHeight * row)
                    .size(CellWidth, CellHeight)
                    .onGloballyPositioned { if (active) drag.compassRects[direction] = it.boundsInRoot() },
            )
        }
    }
}

@Composable
private fun CompassCell(
    slot: GestureSlot,
    direction: SlotDirection,
    chain: List<String>,
    isSelected: Boolean,
    isHovered: Boolean,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    onSelect: () -> Unit,
    modifier: Modifier,
) {
    val tint = LocalGlassTint.current.color
    val special = slot.specialFor(direction)
    val watermarkAlpha by animateFloatAsState(
        when {
            isHovered -> 0.22f
            isSelected -> 0.14f
            else -> 0.06f
        },
        Motion.Snappy,
        label = "compassWatermark",
    )
    val firstPackage = chain.firstOrNull()
    val firstApp = firstPackage?.let(appsByPackage::get)
    val summary = when {
        special != null -> special.label
        chain.isEmpty() -> "empty"
        else -> chain.joinToString { appsByPackage[it]?.label ?: "Not installed" }
    }
    Box(
        modifier = modifier
            .clip(GlassShapes.Tile)
            .then(if (isHovered) Modifier.tintWash(GlassShapes.Tile, 1.2f) else Modifier)
            .clickable(role = Role.Tab, onClick = onSelect)
            .semantics {
                contentDescription = "${directionSpoken(direction)}: $summary"
                selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            directionGlyph(direction),
            contentDescription = null,
            tint = GlassColors.TextPrimary.copy(alpha = watermarkAlpha),
            modifier = Modifier.size(40.dp),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val isCenter = direction == SlotDirection.CENTER
            val iconSize = if (isCenter) 52.dp else 40.dp
            when {
                special != null -> Icon(
                    specialDirectionIcon(special),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(28.dp),
                )
                firstPackage != null && firstApp == null -> Icon(
                    PhosphorIcons.Regular.Question,
                    contentDescription = null,
                    tint = GlassColors.TextPrimary.copy(alpha = 0.4f),
                    modifier = Modifier.size(iconSize * 0.7f),
                )
                firstApp != null -> LauncherAppIcon(
                    bitmap = firstApp.icon,
                    fallback = iconFor(firstApp),
                    modifier = Modifier.size(iconSize),
                )
            }
            if (!isCenter && special == null && chain.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                DepthDots(count = chain.size)
            }
        }
    }
}

/** Tiny tint dots under a directional cell: one per app in its chain. */
@Composable
private fun DepthDots(count: Int) {
    val tint = LocalGlassTint.current.color
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(count.coerceAtMost(SlotDirection.LEFT.maxApps)) {
            Box(
                Modifier
                    .size(4.dp)
                    .drawBehind { drawCircle(tint.copy(alpha = 0.85f)) },
            )
        }
    }
}

@Composable
private fun DirectionRail(
    slot: GestureSlot,
    selected: SlotDirection,
    drag: FolderDragState,
    active: Boolean,
    onSelect: (SlotDirection) -> Unit,
) {
    val tint = LocalGlassTint.current.color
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
                val filled = slot.specialFor(direction) != null || drag.chainFor(slot, direction).isNotEmpty()
                Box(
                    Modifier
                        .size(RailCellWidth, RailHeight)
                        .onGloballyPositioned { if (active) drag.compassRects[direction] = it.boundsInRoot() }
                        .clip(CircleShape)
                        .then(if (hovered) Modifier.tintWash(GlassShapes.Pill, 1.2f) else Modifier)
                        .clickable(role = Role.Tab) { onSelect(direction) }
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
                            .graphicsLayer { alpha = if (filled || isSelected) 1f else 0.55f },
                    )
                }
            }
        }
    }
}
