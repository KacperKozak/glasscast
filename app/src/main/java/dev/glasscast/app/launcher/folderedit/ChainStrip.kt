package dev.glasscast.app.launcher.folderedit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.Question
import com.adamglin.phosphoricons.regular.Trash
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.gestures.longPressDragInRoot
import dev.glasscast.app.launcher.special.specialDirectionIcon
import dev.glasscast.app.ui.theme.GhostIconButton
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.abs

private val StripHeight = 88.dp
private val SlotWidth = 64.dp
private val CenterSlotWidth = 76.dp
private val SlotGap = 2.dp
private val StripIcon = 56.dp
private val CenterIcon = 64.dp

/** Callbacks the strip raises; the editor turns them into store writes. */
internal class ChainStripActions(
    val onReorder: (direction: SlotDirection, from: Int, to: Int) -> Unit,
    val onRemove: (direction: SlotDirection, packageName: String, index: Int) -> Unit,
    val onUndo: (UndoEntry) -> Unit,
    val onClearDirection: (SlotDirection) -> Unit,
    val onRequestPermission: (SpecialDirectionType) -> Unit,
    val onAddApp: () -> Unit,
)

/**
 * The selected direction's chain as large icons, step 1→5 left to right. Hold and drag to reorder,
 * pull out to move it to another direction, drag onto the tray or flick down to remove.
 */
@Composable
internal fun ChainStrip(
    slot: GestureSlot,
    direction: SlotDirection,
    state: FolderEditState,
    drag: FolderDragState,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasSpecialPermission: (SpecialDirectionType) -> Boolean,
    handlers: FolderDragHandlers,
    actions: ChainStripActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val shake = remember { Animatable(0f) }
    LaunchedEffect(state.rejectShakeKey) {
        if (state.rejectShakeKey == 0) return@LaunchedEffect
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
    val slidePx = with(density) { 12.dp.roundToPx() }

    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = StripHeight)
            .onGloballyPositioned { drag.stripRect = it.boundsInRoot() }
            .offset { IntOffset(shake.value.dp.roundToPx(), 0) },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = direction,
            contentAlignment = Alignment.Center,
            transitionSpec = { stripTransition(slidePx) },
            label = "chainStrip",
        ) { shown ->
            val active = transition.targetState == EnterExitState.Visible
            Box(Modifier.fillMaxWidth().heightIn(min = StripHeight), contentAlignment = Alignment.Center) {
                Icon(
                    directionGlyph(shown),
                    contentDescription = null,
                    tint = GlassColors.TextPrimary.copy(alpha = 0.05f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp),
                )
                StripContent(
                    slot, shown, active, state, drag, appsByPackage, iconFor, hasSpecialPermission, handlers, actions,
                )
            }
        }
    }
}

/** New strip content slides 12dp in from the side its direction points to. */
private fun AnimatedContentTransitionScope<SlotDirection>.stripTransition(slidePx: Int): ContentTransform {
    val enter = when (targetState) {
        SlotDirection.LEFT -> slideInHorizontally(Motion.SettleOffset) { -slidePx }
        SlotDirection.RIGHT -> slideInHorizontally(Motion.SettleOffset) { slidePx }
        SlotDirection.UP -> slideInVertically(Motion.SettleOffset) { -slidePx }
        SlotDirection.DOWN -> slideInVertically(Motion.SettleOffset) { slidePx }
        SlotDirection.CENTER -> scaleIn(Motion.Settle, initialScale = 0.96f)
    }
    return (enter + fadeIn(Motion.FadeIn)) togetherWith fadeOut(Motion.FadeOut) using SizeTransform(clip = false)
}

@Composable
private fun StripContent(
    slot: GestureSlot,
    direction: SlotDirection,
    active: Boolean,
    state: FolderEditState,
    drag: FolderDragState,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasSpecialPermission: (SpecialDirectionType) -> Boolean,
    handlers: FolderDragHandlers,
    actions: ChainStripActions,
) {
    val special = slot.specialFor(direction)
    val trayHover = if (drag.payload is FolderDragPayload.TrayApp) drag.hoveredInsertIndex else null
    if (special != null) {
        SpecialRow(
            special = special,
            hasPermission = hasSpecialPermission(special),
            highlighted = trayHover != null,
            onAllow = { actions.onRequestPermission(special) },
            onClear = { actions.onClearDirection(direction) },
        )
        return
    }
    val chain = drag.chainFor(slot, direction)
    val undo = state.undoEntry?.takeIf {
        it.slotIndex == slot.index && it.direction == direction && chain.size < direction.maxApps
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(SlotGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chain.isEmpty()) {
            AddSlot(highlighted = trayHover != null, onClick = actions.onAddApp)
        }
        chain.forEachIndexed { index, pkg ->
            key(pkg) {
                StripSlot(
                    packageName = pkg,
                    index = index,
                    count = chain.size,
                    direction = direction,
                    app = appsByPackage[pkg],
                    iconFor = iconFor,
                    drag = drag,
                    active = active,
                    trayHover = trayHover,
                    handlers = handlers,
                    actions = actions,
                )
            }
        }
        if (undo != null) {
            GhostTextAction(
                text = "Undo",
                color = LocalGlassTint.current.color,
                onClick = { actions.onUndo(undo) },
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun StripSlot(
    packageName: String,
    index: Int,
    count: Int,
    direction: SlotDirection,
    app: LaunchableApp?,
    iconFor: (LaunchableApp) -> ImageVector,
    drag: FolderDragState,
    active: Boolean,
    trayHover: Int?,
    handlers: FolderDragHandlers,
    actions: ChainStripActions,
) {
    val tint = LocalGlassTint.current.color
    val isCenter = direction == SlotDirection.CENTER
    val slotWidth = if (isCenter) CenterSlotWidth else SlotWidth
    val iconSize = if (isCenter) CenterIcon else StripIcon
    val lifted = drag.payload as? FolderDragPayload.StripApp
    val isDragged = lifted != null && lifted.direction == direction && lifted.packageName == packageName
    val pitchPx = with(LocalDensity.current) { (slotWidth + SlotGap).roundToPx() }
    val target = drag.hoveredInsertIndex
    val shift = when {
        lifted == null || isDragged || lifted.direction != direction || target == null -> 0
        lifted.index < target && index in (lifted.index + 1)..target -> -pitchPx
        lifted.index > target && index in target until lifted.index -> pitchPx
        else -> 0
    }
    val animatedShift by animateIntOffsetAsState(IntOffset(shift, 0), Motion.Reorder, label = "stripShift")
    val label = app?.label ?: "Not installed"

    Box(
        Modifier
            .width(slotWidth)
            .onGloballyPositioned { if (active) drag.stripSlotRects[index] = it.boundsInRoot() }
            // Siblings glide aside while dragging; on drop the new order lands in place, so snap home.
            .offset { if (drag.isDragging) animatedShift else IntOffset.Zero }
            .graphicsLayer { alpha = if (isDragged) 0f else 1f }
            .semantics {
                contentDescription = if (isCenter) "$label, tap app" else "$label, step ${index + 1} of $count"
                customActions = buildList {
                    if (!isCenter && index > 0) {
                        add(CustomAccessibilityAction("Move earlier") { actions.onReorder(direction, index, index - 1); true })
                    }
                    if (!isCenter && index < count - 1) {
                        add(CustomAccessibilityAction("Move later") { actions.onReorder(direction, index, index + 1); true })
                    }
                    add(CustomAccessibilityAction("Remove") { actions.onRemove(direction, packageName, index); true })
                }
            }
            .longPressDragInRoot(
                key = packageName,
                // A quick downward pull starts right away so it can be flicked off; sideways waits for the hold.
                startEarly = { it.y > 0f && it.y > abs(it.x) },
                onStart = { position, wasHeld ->
                    handlers.onStart(FolderDragPayload.StripApp(direction, index, packageName), position, wasHeld)
                },
                onMove = handlers.onMove,
                onEnd = handlers.onEnd,
                onCancel = handlers.onCancel,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(iconSize)
                    .then(if (isCenter && trayHover != null) Modifier.tintWash(GlassShapes.Tile, 1.2f) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (app != null) {
                    LauncherAppIcon(bitmap = app.icon, fallback = iconFor(app), modifier = Modifier.size(iconSize))
                } else {
                    Icon(
                        PhosphorIcons.Regular.Question,
                        contentDescription = null,
                        tint = GlassColors.TextPrimary.copy(alpha = 0.4f),
                        modifier = Modifier.size(iconSize * 0.6f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                color = GlassColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!isCenter && trayHover == index) InsertCaret(Alignment.CenterStart, -(SlotGap / 2 + 1.dp), tint)
        if (!isCenter && trayHover == count && index == count - 1) InsertCaret(Alignment.CenterEnd, SlotGap / 2 + 1.dp, tint)
    }
}

@Composable
private fun BoxScope.InsertCaret(
    alignment: Alignment,
    offsetX: Dp,
    color: Color,
) {
    Box(
        Modifier
            .align(alignment)
            .offset(x = offsetX, y = (-8).dp)
            .size(2.dp, 48.dp)
            .background(color, CircleShape),
    )
}

@Composable
private fun AddSlot(highlighted: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(SlotWidth)
            .clip(GlassShapes.Tile)
            .clickable(onClickLabel = "Search apps to add", onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(StripIcon)
                .then(
                    if (highlighted) Modifier.tintWash(GlassShapes.Tile, 1.2f)
                    else Modifier.hairline(GlassShapes.Tile, 0.10f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                PhosphorIcons.Regular.Plus,
                contentDescription = "Add app",
                tint = if (highlighted) LocalGlassTint.current.color else GlassColors.TextMuted,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text("Add", color = GlassColors.TextSubtle, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun SpecialRow(
    special: SpecialDirectionType,
    hasPermission: Boolean,
    highlighted: Boolean,
    onAllow: () -> Unit,
    onClear: () -> Unit,
) {
    val tint = LocalGlassTint.current.color
    Row(
        Modifier
            .fillMaxWidth()
            .clip(GlassShapes.Tile)
            .then(if (highlighted) Modifier.tintWash(GlassShapes.Tile) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(specialDirectionIcon(special), contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Text(special.label, color = GlassColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                special.subtitle,
                color = GlassColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!hasPermission) {
            GhostTextAction(text = "Allow ›", color = tint, onClick = onAllow)
        }
        GhostIconButton(
            icon = PhosphorIcons.Regular.Trash,
            contentDescription = "Remove ${special.label}",
            onClick = onClear,
            size = 36.dp,
            iconSize = 17.dp,
        )
    }
}

/** Plain text action with no chrome: used for Undo, Allow, Clear and Auto. */
@Composable
internal fun GhostTextAction(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .clip(GlassShapes.Pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
