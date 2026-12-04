package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.GearSix
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import com.adamglin.phosphoricons.regular.Plus
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassIconButton
import dev.glasscast.app.ui.theme.GlassPill
import dev.glasscast.app.ui.theme.GlassSectionLabel
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.glassSurface
import dev.glasscast.app.ui.theme.tintedGlass
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val SlotHoldMillis = 420L

@Composable
internal fun LauncherHome(
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    slotIconFor: (GestureSlot) -> ImageVector?,
    onLaunch: (LaunchableApp, Rect?) -> Unit,
    onEditSlot: (Int) -> Unit,
    onReportSlotBounds: (Int, GestureSlot, Rect) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var drag by remember(gridPreset) { mutableStateOf<SlotDrag?>(null) }
    Box(
        modifier
            .fillMaxSize()
            // Gentle vignette: lets the blurred wallpaper breathe in the middle.
            .background(
                Brush.verticalGradient(
                    0f to GlassColors.GlassBase.copy(alpha = 0.66f),
                    0.36f to GlassColors.GlassBase.copy(alpha = 0.34f),
                    0.62f to GlassColors.GlassBase.copy(alpha = 0.22f),
                    1f to GlassColors.GlassBase.copy(alpha = 0.80f),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        HomeClock(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, top = 64.dp),
        )
        GlassIconButton(
            icon = PhosphorIcons.Regular.GearSix,
            contentDescription = "Settings",
            onClick = onOpenSettings,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 22.dp, top = 10.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 22.dp, end = 22.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GestureSlotsCluster(
                gridPreset, slots, appsByPackage, iconFor, slotIconFor,
                onLaunch, onEditSlot, onReportSlotBounds,
                onDrag = { drag = it },
                modifier = Modifier.graphicsLayer { alpha = if (drag == null) 1f else 0f },
            )
            Spacer(Modifier.height(18.dp))
            HomeSearchPill(
                onOpenSearch,
                modifier = Modifier.graphicsLayer { alpha = if (drag == null) 1f else 0.20f },
            )
        }
        drag?.let { active ->
            val slot = slots.getOrNull(active.slotIndex)
            if (slot != null) {
                val centerIcon = slotIconFor(slot)
                    ?: slot.primaryPackage?.let(appsByPackage::get)?.let(iconFor)
                    ?: PhosphorIcons.Regular.Folder
                DirectionalPreview(
                    slot, active, centerIcon, appsByPackage, iconFor, Modifier.matchParentSize(),
                )
            }
        }
    }
}

@Composable
private fun HomeClock(modifier: Modifier = Modifier) {
    val now by produceState(ZonedDateTime.now()) {
        while (true) {
            value = ZonedDateTime.now()
            delay(60_000L - Math.floorMod(System.currentTimeMillis(), 60_000L))
        }
    }
    val locale = Locale.getDefault()
    val today = now.toLocalDate()

    Column(modifier) {
        Text(
            text = now.format(DateTimeFormatter.ofPattern("HH:mm", locale)),
            color = GlassColors.TextPrimary,
            fontSize = 78.sp,
            lineHeight = 82.sp,
            letterSpacing = (-2).sp,
            fontWeight = FontWeight.ExtraLight,
            modifier = Modifier.padding(start = 2.dp),
        )
        Spacer(Modifier.height(26.dp))
        GlassSectionLabel(
            text = today.month.getDisplayName(TextStyle.FULL_STANDALONE, locale),
            modifier = Modifier.padding(start = 6.dp),
            color = GlassColors.TextPrimary.copy(alpha = 0.62f),
        )
        Spacer(Modifier.height(10.dp))
        WeekStrip(today, locale)
    }
}

@Composable
private fun WeekStrip(today: LocalDate, locale: Locale) {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    Row(Modifier.fillMaxWidth()) {
        repeat(7) { index ->
            val date = monday.plusDays(index.toLong())
            val isToday = date == today
            Box(Modifier.weight(1f).height(64.dp), contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .width(40.dp)
                        .then(if (isToday) Modifier.luminousGlow().tintedGlass(GlassShapes.Pill, GlassColors.Accent) else Modifier)
                        .padding(vertical = 9.dp)
                        .clearAndSetSemantics {
                            contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))
                            selected = isToday
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        date.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                        color = if (isToday) GlassColors.Accent else GlassColors.TextPrimary.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        date.dayOfMonth.toString(),
                        color = if (isToday) GlassColors.TextPrimary else GlassColors.TextPrimary.copy(alpha = 0.78f),
                        fontSize = 15.sp,
                        fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Light,
                    )
                }
            }
        }
    }
}

/** Soft halo drawn behind the today pill. */
private fun Modifier.luminousGlow(): Modifier = drawBehind {
    drawCircle(
        brush = Brush.radialGradient(
            listOf(GlassColors.Accent.copy(alpha = 0.20f), GlassColors.Accent.copy(alpha = 0f)),
            center = center,
            radius = size.maxDimension * 0.85f,
        ),
        radius = size.maxDimension * 0.85f,
    )
}

private data class SlotAim(val direction: SlotDirection, val stepIndex: Int)

private data class SlotDrag(val slotIndex: Int, val centerInRoot: Offset, val aim: SlotAim)

@Composable
private fun GestureSlotsCluster(
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    slotIconFor: (GestureSlot) -> ImageVector?,
    onLaunch: (LaunchableApp, Rect?) -> Unit,
    onEditSlot: (Int) -> Unit,
    onReportSlotBounds: (Int, GestureSlot, Rect) -> Unit,
    onDrag: (SlotDrag?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.widthIn(max = 264.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(gridPreset.rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                repeat(gridPreset.columns) { column ->
                    val index = row * gridPreset.columns + column
                    val slot = slots.getOrNull(index) ?: GestureSlot(index)
                    if (slot.isEmpty) {
                        Box(
                            Modifier.size(46.dp)
                                .clickable(onClickLabel = "Edit folder") { onEditSlot(index) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                PhosphorIcons.Regular.Plus,
                                contentDescription = "Empty folder #${index + 1}",
                                tint = GlassColors.TextMuted,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    } else {
                        val primary = slot.primaryPackage?.let(appsByPackage::get)
                        GestureSlotTile(
                            slot = slot,
                            label = primary?.label ?: "Folder #${index + 1}",
                            icon = slotIconFor(slot) ?: primary?.let(iconFor) ?: PhosphorIcons.Regular.Folder,
                            onDrag = onDrag,
                            onLaunch = { pkg, bounds ->
                                pkg?.let(appsByPackage::get)?.let { onLaunch(it, bounds) }
                            },
                            onEdit = { onEditSlot(index) },
                            onReportBounds = { onReportSlotBounds(index, slot, it) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureSlotTile(
    slot: GestureSlot,
    label: String,
    icon: ImageVector,
    onDrag: (SlotDrag?) -> Unit,
    onLaunch: (String?, Rect?) -> Unit,
    onEdit: () -> Unit,
    onReportBounds: (Rect) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var slotCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    val dragCallback by rememberUpdatedState(onDrag)
    val launchCallback by rememberUpdatedState(onLaunch)
    val editCallback by rememberUpdatedState(onEdit)
    val tapPackage = slot.centerPackage ?: slot.primaryPackage

    Box(
        modifier = Modifier.size(46.dp)
            .onGloballyPositioned { slotCenterInRoot = it.boundsInRoot().center }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label = "Open $label") {
                    onLaunch(tapPackage, bounds)
                    true
                }
                onLongClick(label = "Edit folder") {
                    onEdit()
                    true
                }
            }
            .pointerInput(slot) {
                val holdSlop = 18.dp.toPx()
                val dragSlop = 24.dp.toPx()
                val deepDragStart = 64.dp.toPx()
                val stepDistance = 42.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var canHold = true
                    var remaining = SlotHoldMillis
                    var aim: SlotAim? = null
                    var dragged = false
                    try {
                        while (true) {
                            val event = if (canHold) withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                else awaitPointerEvent()
                            if (event == null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                editCallback()
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break

                            val elapsed = change.uptimeMillis - down.uptimeMillis
                            val displacement = change.position - down.position
                            val distance = displacement.getDistance()
                            canHold = canHold && distance < holdSlop
                            remaining = (SlotHoldMillis - elapsed).coerceAtLeast(1)
                            change.consume()

                            val axisDistance = maxOf(abs(displacement.x), abs(displacement.y))
                            dragged = dragged || distance >= dragSlop
                            val nextAim = if (dragged && distance >= dragSlop) {
                                val direction = displacement.slotDirection()
                                val step = if (axisDistance <= deepDragStart) 0
                                    else 1 + ((axisDistance - deepDragStart) / stepDistance).toInt()
                                SlotAim(direction, step.coerceAtMost(slot.appsFor(direction).lastIndex.coerceAtLeast(0)))
                            } else {
                                null
                            }
                            if (aim != nextAim) {
                                aim = nextAim
                                if (aim != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dragCallback(aim?.let { SlotDrag(slot.index, slotCenterInRoot, it) })
                            }
                            if (!change.pressed) {
                                val pkg = aim?.let { slot.appsFor(it.direction).getOrNull(it.stepIndex) }
                                when {
                                    pkg != null -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        launchCallback(pkg, bounds)
                                    }
                                    !dragged && elapsed < SlotHoldMillis -> launchCallback(tapPackage, bounds)
                                    canHold && elapsed >= SlotHoldMillis -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        editCallback()
                                    }
                                }
                                break
                            }
                        }
                    } finally {
                        if (aim != null) dragCallback(null)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = GlassColors.TextPrimary,
            modifier = Modifier.size(26.dp).onGloballyPositioned {
                val updated = it.boundsInWindow().toAndroidRect()
                bounds = updated
                onReportBounds(updated)
            },
        )
    }
}

private fun Offset.slotDirection(): SlotDirection = when {
    abs(x) > abs(y) -> if (x < 0) SlotDirection.LEFT else SlotDirection.RIGHT
    else -> if (y < 0) SlotDirection.UP else SlotDirection.DOWN
}

internal fun ComposeRect.toAndroidRect(): Rect =
    Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

private data class PreviewItem(
    val aim: SlotAim,
    val label: String,
    val icon: ImageVector,
)

@Composable
private fun DirectionalPreview(
    slot: GestureSlot,
    drag: SlotDrag,
    centerIcon: ImageVector,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    modifier: Modifier,
) {
    val items = SlotDirection.entries.filter { it != SlotDirection.CENTER }.flatMap { direction ->
        slot.appsFor(direction).mapIndexed { index, pkg ->
            val app = appsByPackage[pkg]
            PreviewItem(SlotAim(direction, index), app?.label ?: pkg, app?.let(iconFor) ?: PhosphorIcons.Regular.Folder)
        }
    }
    val activeIndex = items.indexOfFirst { it.aim == drag.aim }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Layout(
        modifier = modifier.onGloballyPositioned { origin = it.positionInRoot() },
        content = {
            Box(
                Modifier.size(38.dp).glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(centerIcon, null, tint = GlassColors.TextPrimary, modifier = Modifier.size(26.dp))
            }
            items.forEachIndexed { index, item ->
                val active = index == activeIndex
                Box(
                    Modifier.size(34.dp)
                        .then(if (active) Modifier.luminousGlow().graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                        } else Modifier)
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.93f))
                        .then(if (active) Modifier.tintedGlass(GlassShapes.Pill, GlassColors.Accent) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        item.icon, item.label,
                        tint = if (active) GlassColors.Accent else GlassColors.TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            if (activeIndex >= 0) {
                Text(
                    items[activeIndex].label,
                    modifier = Modifier.widthIn(max = 160.dp)
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.96f))
                        .tintedGlass(GlassShapes.Pill, GlassColors.Accent)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    color = GlassColors.TextPrimary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val padding = 8.dp.roundToPx().coerceAtMost(minOf(width, height) / 2)
        val placeables = measurables.map {
            it.measure(Constraints(maxWidth = width - 2 * padding, maxHeight = height - 2 * padding))
        }
        val anchor = drag.centerInRoot - origin
        val radius = 20.dp.toPx()
        val edgeX = (padding + radius).coerceAtMost(width / 2f)
        val edgeY = (padding + radius).coerceAtMost(height / 2f)
        val safeCenters = ComposeRect(edgeX, edgeY, width - edgeX, height - edgeY)
        val pitch = 40.dp.toPx()
        val clearance = 38.dp.toPx()
        val centers = mutableListOf(anchor)
        // Keep a chain in its direction and use adjacent lanes when an edge cuts its first lane short.
        SlotDirection.entries.filter { it != SlotDirection.CENTER }.forEach { direction ->
            val step = when (direction) {
                SlotDirection.LEFT -> Offset(-pitch, 0f)
                SlotDirection.RIGHT -> Offset(pitch, 0f)
                SlotDirection.UP -> Offset(0f, -54.dp.toPx())
                SlotDirection.DOWN -> Offset(0f, pitch)
                SlotDirection.CENTER -> Offset.Zero
            }
            val across = if (step.x == 0f) Offset(pitch, 0f) else Offset(0f, -pitch)
            val limit = (maxOf(width, height) / pitch).toInt() + 1
            val candidates = sequence {
                for (lane in 0..(2 * limit)) {
                    val laneIndex = if (lane % 2 == 0) -lane / 2 else (lane + 1) / 2
                    for (depth in 1..limit) {
                        val point = anchor + step * depth.toFloat() + across * laneIndex.toFloat()
                        if (point in safeCenters) yield(point)
                    }
                }
            }.iterator()

            repeat(slot.appsFor(direction).size) {
                var point = anchor + step * (it + 1).toFloat()
                while (candidates.hasNext()) {
                    val candidate = candidates.next()
                    if (centers.none { abs(it.x - candidate.x) < clearance && abs(it.y - candidate.y) < clearance }) {
                        point = candidate
                        break
                    }
                }
                centers += Offset(
                    point.x.coerceIn(safeCenters.left, safeCenters.right),
                    point.y.coerceIn(safeCenters.top, safeCenters.bottom),
                )
            }
        }

        layout(width, height) {
            centers.forEachIndexed { index, point ->
                val pill = placeables[index]
                pill.place(
                    (point.x - pill.width / 2f).roundToInt().coerceIn(padding, width - padding - pill.width),
                    (point.y - pill.height / 2f).roundToInt().coerceIn(padding, height - padding - pill.height),
                    zIndex = if (index == activeIndex + 1 && activeIndex >= 0) 1f else 0f,
                )
            }
            if (activeIndex >= 0) {
                val label = placeables.last()
                val point = centers[activeIndex + 1]
                label.place(
                    (point.x - label.width / 2f).roundToInt().coerceIn(padding, width - padding - label.width),
                    (point.y - radius - label.height - 4.dp.toPx()).roundToInt()
                        .coerceIn(padding, height - padding - label.height),
                    zIndex = 2f,
                )
            }
        }
    }
}

@Composable
private fun HomeSearchPill(onOpenSearch: () -> Unit, modifier: Modifier = Modifier) {
    GlassPill(
        modifier = modifier.fillMaxWidth(),
        onClick = onOpenSearch,
        onClickLabel = "Open search",
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Icon(
            PhosphorIcons.Regular.MagnifyingGlass,
            contentDescription = null,
            tint = GlassColors.Accent,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            "Search or swipe up",
            color = GlassColors.TextMuted,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.weight(1f),
        )
    }
}

internal fun Modifier.onLauncherSwipe(up: Boolean, onSwipe: () -> Unit): Modifier =
    pointerInput(up) {
        val threshold = 40.dp.toPx()
        var displacement = 0f
        detectVerticalDragGestures(
            onDragStart = { displacement = 0f },
            onDragEnd = {
                if ((if (up) -displacement else displacement) >= threshold) onSwipe()
            },
            onVerticalDrag = { _, amount -> displacement += amount },
        )
    }
