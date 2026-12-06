package dev.glasscast.app.launcher.home.slots

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.special.SpecialGestureItem
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.toAndroidRect
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Furthest the folder icon leans toward a flick before the chain blooms. */
private val MaxPull = 10.dp

/**
 * A single folder/app tile with the directional launch gesture: tap launches, a [SlotHoldMillis] hold edits,
 * and a drag locks a direction, blooms the chain after [ChainRevealDelayMillis] and aims at chain items
 * (midpoint boundaries along a straight chain, nearest icon on a wrapped chain).
 */
@Composable
internal fun GestureSlotTile(
    slot: GestureSlot,
    label: String,
    icon: ImageVector,
    bitmap: ImageBitmap?,
    isFolder: Boolean,
    cellSize: Dp,
    iconSize: Dp,
    overlayBounds: ComposeRect,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    onDrag: (SlotDrag?) -> Unit,
    onLaunch: (String?, Rect?) -> Unit,
    onEdit: () -> Unit,
    onReportBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val maxPullPx = with(LocalDensity.current) { MaxPull.toPx() }
    val scope = rememberCoroutineScope()
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var slotCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var pullTarget by remember { mutableStateOf(Offset.Zero) }
    val pullOffset by animateOffsetAsState(
        targetValue = pullTarget,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "slotPull",
    )
    val launchPulse = remember { Animatable(0f) }
    val currentOverlayBounds by rememberUpdatedState(overlayBounds)
    val specialItemsProvider by rememberUpdatedState(specialItemsFor)
    val dragCallback by rememberUpdatedState(onDrag)
    val launchCallback by rememberUpdatedState(onLaunch)
    val editCallback by rememberUpdatedState(onEdit)
    val currentSlot by rememberUpdatedState(slot)

    fun triggerLaunchPulse() {
        scope.launch {
            launchPulse.snapTo(0.01f)
            launchPulse.animateTo(1f, tween(durationMillis = 240))
            launchPulse.snapTo(0f)
        }
    }

    // Read callbacks/slot through rememberUpdatedState: the pointerInput coroutine outlives
    // recompositions, and a captured `::tap` reference kept the first onLaunch (empty app map).
    fun tap() {
        val s = currentSlot
        if (s.isEmpty) editCallback() else {
            triggerLaunchPulse()
            launchCallback(s.centerPackage ?: s.primaryPackage, bounds)
        }
    }

    Box(
        modifier = modifier.size(cellSize)
            .onGloballyPositioned { slotCenterInRoot = it.boundsInRoot().center }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label = "Open $label") {
                    tap()
                    true
                }
                onLongClick(label = "Edit folder") {
                    onEdit()
                    true
                }
            }
            .pointerInput(slot) {
                val holdSlop = 18.dp.toPx()
                val dragSlop = 22.dp.toPx()
                val unlockDeadzone = 16.dp.toPx()
                val pitchPx = ChainPitch.toPx()
                val safePadPx = ChainSafePad.toPx()
                val maxSideCancelPx = 175.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(down)
                    val startTimeMs = down.uptimeMillis
                    var lastMoveTime = startTimeMs
                    var canHold = true
                    var holdRemaining = SlotHoldMillis
                    var lockedDirection: SlotDirection? = null
                    var aim: SlotAim? = null
                    var dragged = false
                    var dragStartTimeMs = 0L
                    var previewRevealed = false
                    try {
                        while (true) {
                            val timeoutMs = when {
                                canHold -> holdRemaining
                                dragged && !previewRevealed -> (ChainRevealDelayMillis - (lastMoveTime - dragStartTimeMs)).coerceAtLeast(1L)
                                else -> null
                            }
                            val event = if (timeoutMs != null) {
                                withTimeoutOrNull(timeoutMs) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                if (canHold) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    editCallback()
                                    break
                                } else if (dragged && !previewRevealed) {
                                    previewRevealed = true
                                    pullTarget = Offset.Zero
                                    if (aim != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    dragCallback(SlotDrag(slot.index, slotCenterInRoot, aim))
                                    continue
                                }
                            }
                            val change = event!!.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break

                            if (change.pressed) {
                                tracker.addPointerInputChange(change)
                                lastMoveTime = change.uptimeMillis
                            }
                            val elapsed = change.uptimeMillis - startTimeMs
                            val displacement = change.position - down.position
                            val distance = displacement.getDistance()
                            canHold = canHold && distance < holdSlop
                            holdRemaining = (SlotHoldMillis - elapsed).coerceAtLeast(1L)
                            change.consume()

                            if (!dragged && distance >= dragSlop) {
                                dragged = true
                                dragStartTimeMs = change.uptimeMillis
                            }
                            if (lockedDirection == null && dragged && distance >= dragSlop) {
                                lockedDirection = displacement.slotDirection()
                            } else if (lockedDirection != null) {
                                val dir = lockedDirection!!
                                val along = displacement.axisProjection(dir)
                                val countForDir = slot.specialFor(dir)?.let { specialItemsProvider(it).size }
                                    ?: slot.appsFor(dir).size
                                val ob = currentOverlayBounds
                                val localAnchor = slotCenterInRoot - ob.topLeft
                                val layoutForDir = computeChainLayout(
                                    anchor = localAnchor,
                                    direction = dir,
                                    count = countForDir,
                                    rootSize = IntSize(ob.width.roundToInt(), ob.height.roundToInt()),
                                    pitch = pitchPx,
                                    safePad = safePadPx,
                                )
                                val shouldUnlock = if (previewRevealed && layoutForDir.isWrapped) {
                                    distance < unlockDeadzone || along < -14.dp.toPx()
                                } else {
                                    along < unlockDeadzone
                                }
                                if (shouldUnlock) {
                                    lockedDirection = null
                                }
                            }

                            var justRevealed = false
                            if (dragged && !previewRevealed && change.pressed) {
                                if (change.uptimeMillis - dragStartTimeMs >= ChainRevealDelayMillis) {
                                    previewRevealed = true
                                    justRevealed = true
                                    pullTarget = Offset.Zero
                                } else {
                                    // Subtle tactile pull on the folder icon during a fast flick before the chain blooms.
                                    val dir = lockedDirection
                                    pullTarget = when (dir) {
                                        SlotDirection.UP -> Offset(0f, -(displacement.axisProjection(dir) * 0.22f).coerceIn(0f, maxPullPx))
                                        SlotDirection.DOWN -> Offset(0f, (displacement.axisProjection(dir) * 0.22f).coerceIn(0f, maxPullPx))
                                        SlotDirection.LEFT -> Offset(-(displacement.axisProjection(dir) * 0.22f).coerceIn(0f, maxPullPx), 0f)
                                        SlotDirection.RIGHT -> Offset((displacement.axisProjection(dir) * 0.22f).coerceIn(0f, maxPullPx), 0f)
                                        else -> Offset.Zero
                                    }
                                }
                            }

                            val nextAim = lockedDirection?.let { direction ->
                                val alongAxis = displacement.axisProjection(direction).coerceAtLeast(0f)
                                val perpAxis = displacement.perpProjection(direction)
                                // Fast flick only while the chain hasn't bloomed yet; once revealed, select immediately.
                                val fast = !previewRevealed
                                val specialType = slot.specialFor(direction)
                                val appsCount = if (specialType != null) {
                                    specialItemsProvider(specialType).size
                                } else {
                                    slot.appsFor(direction).size
                                }
                                val ob = currentOverlayBounds
                                val localAnchor = slotCenterInRoot - ob.topLeft
                                val chainLayout = computeChainLayout(
                                    anchor = localAnchor,
                                    direction = direction,
                                    count = appsCount,
                                    rootSize = IntSize(ob.width.roundToInt(), ob.height.roundToInt()),
                                    pitch = pitchPx,
                                    safePad = safePadPx,
                                )
                                val step = when {
                                    appsCount <= 0 -> -1
                                    fast -> 0
                                    chainLayout.isWrapped && previewRevealed -> {
                                        val localPointer = localAnchor + displacement
                                        var nearestIdx = 0
                                        var nearestDist = Float.MAX_VALUE
                                        chainLayout.centers.forEachIndexed { idx, center ->
                                            val d = (localPointer - center).getDistance()
                                            if (d < nearestDist) {
                                                nearestDist = d
                                                nearestIdx = idx
                                            }
                                        }
                                        if (nearestDist > 130.dp.toPx()) -1 else nearestIdx
                                    }
                                    else -> {
                                        // Exact visual midpoint boundaries: item i is centered at (i + 1) * pitchPx.
                                        val maxAlong = (appsCount + 0.85f) * pitchPx
                                        val canceledByDistance = alongAxis > maxAlong || perpAxis > maxSideCancelPx
                                        when {
                                            canceledByDistance -> -1
                                            alongAxis < pitchPx * 1.5f -> 0
                                            else -> ((alongAxis - pitchPx * 0.5f) / pitchPx).toInt()
                                                .coerceIn(0, (appsCount - 1).coerceAtLeast(0))
                                        }
                                    }
                                }
                                SlotAim(direction, step)
                            }
                            val changedAim = aim != nextAim
                            aim = nextAim
                            if (previewRevealed && (justRevealed || changedAim || !change.pressed)) {
                                if ((justRevealed || changedAim) && aim != null && change.pressed) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (change.pressed) {
                                    dragCallback(SlotDrag(slot.index, slotCenterInRoot, aim))
                                }
                            }
                            if (!change.pressed) {
                                pullTarget = Offset.Zero
                                val specialItem = aim?.let { a ->
                                    slot.specialFor(a.direction)?.let { type ->
                                        specialItemsProvider(type).getOrNull(a.stepIndex)
                                    }
                                }
                                val pkg = if (specialItem == null) {
                                    aim?.let { slot.appsFor(it.direction).getOrNull(it.stepIndex) }
                                } else null
                                when {
                                    specialItem != null -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (previewRevealed) dragCallback(SlotDrag(slot.index, slotCenterInRoot, aim, committed = true))
                                        triggerLaunchPulse()
                                        specialItem.onTrigger()
                                    }
                                    pkg != null -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (previewRevealed) dragCallback(SlotDrag(slot.index, slotCenterInRoot, aim, committed = true))
                                        triggerLaunchPulse()
                                        launchCallback(pkg, bounds)
                                    }
                                    !dragged && elapsed < SlotHoldMillis -> tap()
                                    canHold && elapsed >= SlotHoldMillis -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        editCallback()
                                    }
                                }
                                break
                            }
                        }
                    } finally {
                        pullTarget = Offset.Zero
                        if (previewRevealed) dragCallback(null)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val pulse = launchPulse.value
        val accent = LocalGlassTint.current.color
        // Pull scale follows the pull distance, so releasing the pull eases back instead of snapping 1.07 -> 1.
        val pullFraction = (pullOffset.getDistance() / maxPullPx).coerceIn(0f, 1f)
        val activeScale = if (pulse > 0f) 1f + 0.16f * (1f - pulse) else 1f + 0.07f * pullFraction
        Box(
            Modifier.size(iconSize)
                .drawBehind {
                    if (pulse > 0f) {
                        val ringRadius = size.maxDimension * (0.48f + 0.44f * pulse)
                        val alpha = (1f - pulse) * 0.65f
                        drawCircle(
                            color = accent.copy(alpha = alpha * 0.28f),
                            radius = ringRadius,
                        )
                        drawCircle(
                            color = accent.copy(alpha = alpha),
                            radius = ringRadius,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                .graphicsLayer {
                    translationX = pullOffset.x
                    translationY = pullOffset.y
                    scaleX = activeScale
                    scaleY = activeScale
                }
                .onGloballyPositioned {
                    val updated = it.boundsInWindow().toAndroidRect()
                    bounds = updated
                    onReportBounds(updated)
                },
            contentAlignment = Alignment.Center,
        ) {
            LauncherAppIcon(
                bitmap = bitmap,
                fallback = icon,
                modifier = Modifier.size(if (isFolder) iconSize * 0.78f else iconSize),
            )
        }
    }
}
