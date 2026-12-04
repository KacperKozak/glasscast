package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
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
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassIconButton
import dev.glasscast.app.ui.theme.GlassPill
import dev.glasscast.app.ui.theme.GlassSectionLabel
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.glassSurface
import dev.glasscast.app.ui.theme.tintedGlass
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SlotHoldMillis = 420L
private const val SlotFlickMillis = 190L
private const val ChainRevealDelayMillis = 135L

internal data class SpecialGestureItem(
    val label: String,
    val badgeText: String? = null,
    val bitmap: ImageBitmap? = null,
    val icon: ImageVector? = null,
    val onTrigger: () -> Unit,
)

@Composable
internal fun LauncherHome(
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    slotIconFor: (GestureSlot) -> ImageVector?,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    eventDots: Map<LocalDate, List<Int>>,
    onRequestMonthDots: (LocalDate, LocalDate) -> Unit,
    onCalendarBlurChanged: (Float) -> Unit,
    onOpenCalendarDate: (LocalDate) -> Unit,
    editingSlotIndex: Int?,
    onSelectEditSlot: (Int) -> Unit,
    onSwapSlots: (Int, Int) -> Unit,
    onSelectGridPreset: (GridPreset) -> Unit,
    onDismissEdit: () -> Unit,
    inlineEditorContent: (@Composable () -> Unit)?,
    onLaunch: (LaunchableApp, Rect?) -> Unit,
    onEditSlot: (Int) -> Unit,
    onReportSlotBounds: (Int, GestureSlot, Rect) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEditing = editingSlotIndex != null
    var drag by remember(gridPreset, isEditing) { mutableStateOf<SlotDrag?>(null) }
    var overlayBounds by remember { mutableStateOf(ComposeRect.Zero) }
    val clusterAlpha by animateFloatAsState(
        targetValue = if (drag == null) 1f else 0.14f,
        animationSpec = tween(durationMillis = 120),
        label = "clusterAlpha",
    )
    val searchPillAlpha by animateFloatAsState(
        targetValue = if (drag == null) 1f else 0.18f,
        animationSpec = tween(durationMillis = 120),
        label = "searchPillAlpha",
    )
    val topChromeAlpha by animateFloatAsState(
        targetValue = if (isEditing) 0f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "topChromeAlpha",
    )
    Box(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .onGloballyPositioned { overlayBounds = it.boundsInRoot() }
            .then(
                if (isEditing) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissEdit,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (topChromeAlpha > 0.01f) {
            HomeClock(
                eventDots = eventDots,
                onRequestMonthDots = onRequestMonthDots,
                onCalendarBlurChanged = onCalendarBlurChanged,
                onOpenCalendarDate = onOpenCalendarDate,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, top = 64.dp)
                    .graphicsLayer { alpha = topChromeAlpha },
            )
            GlassIconButton(
                icon = PhosphorIcons.Regular.GearSix,
                contentDescription = "Settings",
                onClick = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 22.dp, top = 10.dp)
                    .graphicsLayer { alpha = topChromeAlpha },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .then(if (isEditing) Modifier.imePadding() else Modifier)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isEditing && inlineEditorContent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 14.dp),
                ) {
                    inlineEditorContent()
                }
            }
            GestureSlotsCluster(
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                iconFor = iconFor,
                slotIconFor = slotIconFor,
                specialItemsFor = specialItemsFor,
                overlayBounds = overlayBounds,
                editingSlotIndex = editingSlotIndex,
                onSelectEditSlot = onSelectEditSlot,
                onSwapSlots = onSwapSlots,
                onLaunch = onLaunch,
                onEditSlot = onEditSlot,
                onReportSlotBounds = onReportSlotBounds,
                onDrag = { drag = it },
                modifier = Modifier.graphicsLayer { alpha = clusterAlpha },
            )
            Spacer(Modifier.height(if (isEditing) 18.dp else 42.dp))
            if (isEditing) {
                InlineGridPresetRow(
                    selected = gridPreset,
                    onSelect = onSelectGridPreset,
                )
            } else {
                HomeSearchHint(
                    onOpenSearch,
                    modifier = Modifier.graphicsLayer { alpha = searchPillAlpha },
                )
            }
        }
        if (!isEditing) {
            drag?.let { active ->
                val slot = slots.getOrNull(active.slotIndex)
                if (slot != null) {
                    val centerApp = slot.centerPackage?.let(appsByPackage::get)
                    val centerIcon = centerApp?.let(iconFor) ?: slotIconFor(slot) ?: PhosphorIcons.Regular.Folder
                    DirectionalPreview(
                        slot, active, centerIcon,
                        centerApp?.takeUnless(hasIconOverride)?.icon,
                        appsByPackage, iconFor, hasIconOverride, specialItemsFor, Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineGridPresetRow(
    selected: GridPreset,
    onSelect: (GridPreset) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GridPreset.entries.forEach { preset ->
            GlassChip(
                label = preset.label,
                selected = preset == selected,
                compact = true,
                onClick = { onSelect(preset) },
            )
        }
    }
}

@Composable
private fun HomeClock(
    eventDots: Map<LocalDate, List<Int>>,
    onRequestMonthDots: (LocalDate, LocalDate) -> Unit,
    onCalendarBlurChanged: (Float) -> Unit,
    onOpenCalendarDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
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
        HomeCalendar(
            today = today,
            locale = locale,
            eventDots = eventDots,
            onRequestMonthDots = onRequestMonthDots,
            onMonthProgressChanged = onCalendarBlurChanged,
            onOpenCalendarDate = onOpenCalendarDate,
        )
    }
}

private enum class CalendarDragAxis { HORIZONTAL_WEEK, VERTICAL_MONTH, HORIZONTAL_PAGE }

@Composable
private fun HomeCalendar(
    today: LocalDate,
    locale: Locale,
    eventDots: Map<LocalDate, List<Int>>,
    onRequestMonthDots: (LocalDate, LocalDate) -> Unit,
    onMonthProgressChanged: (Float) -> Unit,
    onOpenCalendarDate: (LocalDate) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // 0f = minimal (active day only on left), 1f = full 1-week strip
    val weekProgress = remember { Animatable(1f).apply { updateBounds(0f, 1f) } }
    // 0f = collapsed (minimal or 1-week), 1f = full month grid
    val monthProgress = remember { Animatable(0f).apply { updateBounds(0f, 1f) } }
    // Horizontal page slide offset in px while browsing months in full-month view
    val monthPageOffset = remember { Animatable(0f) }
    var monthOffset by remember { mutableStateOf(0) }
    var calendarMotion by remember { mutableStateOf<Job?>(null) }

    val blurCallback by rememberUpdatedState(onMonthProgressChanged)
    LaunchedEffect(monthProgress) {
        snapshotFlow { monthProgress.value }.collect { blurCallback(it) }
    }

    val displayedMonth = remember(today, monthOffset) {
        YearMonth.from(today).plusMonths(monthOffset.toLong())
    }
    LaunchedEffect(displayedMonth) {
        onRequestMonthDots(displayedMonth.atDay(1).minusDays(7), displayedMonth.atEndOfMonth().plusDays(7))
    }
    val monthWeeks = remember(displayedMonth) {
        val firstDay = displayedMonth.atDay(1)
        val lastDay = displayedMonth.atEndOfMonth()
        val startMonday = firstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val endSunday = lastDay.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        buildList {
            var cur = startMonday
            while (!cur.isAfter(endSunday)) {
                add(cur)
                cur = cur.plusWeeks(1)
            }
        }
    }

    fun settleWeek(expanded: Boolean, velocity: Float = 0f) {
        calendarMotion?.cancel()
        calendarMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            weekProgress.animateTo(
                targetValue = if (expanded) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                initialVelocity = velocity,
            )
        }
    }

    fun settleMonth(open: Boolean, velocity: Float = 0f) {
        calendarMotion?.cancel()
        calendarMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            monthProgress.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                initialVelocity = velocity,
            )
            if (!open) monthOffset = 0
        }
    }

    fun settleMonthPage(deltaMonths: Int, widthPx: Float, velocityX: Float = 0f) {
        calendarMotion?.cancel()
        calendarMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (deltaMonths == 0) {
                monthPageOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium),
                    initialVelocity = velocityX,
                )
            } else {
                val exitTarget = if (deltaMonths > 0) -widthPx * 0.45f else widthPx * 0.45f
                monthPageOffset.animateTo(
                    targetValue = exitTarget,
                    animationSpec = tween(durationMillis = 90),
                )
                monthOffset += deltaMonths
                monthPageOffset.snapTo(-exitTarget)
                monthPageOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium),
                )
            }
        }
    }

    val mp = monthProgress.value
    val wp = weekProgress.value
    val headerLabel = remember(displayedMonth, today, locale, mp) {
        val target = if (mp > 0.25f) displayedMonth else YearMonth.from(today)
        val monthName = target.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        if (target.year != today.year) "$monthName ${target.year}" else monthName
    }

    Column(
        Modifier.fillMaxWidth()
            .pointerInput(haptic) {
                val weekRangePx = 170.dp.toPx()
                val monthRangePx = 190.dp.toPx()
                val pageThresholdPx = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(down)
                    var axis: CalendarDragAxis? = null
                    var lastX = down.position.x
                    var lastY = down.position.y
                    var lastSampleTime = down.uptimeMillis
                    var lastMotionTime = down.uptimeMillis
                    var lastVelX = 0f
                    var lastVelY = 0f
                    var curWeek = weekProgress.value
                    var curMonth = monthProgress.value
                    var curPageX = monthPageOffset.value
                    var released = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break

                            if (!change.pressed) {
                                if (axis != null) {
                                    change.consume()
                                    released = true
                                    val vel = if (change.uptimeMillis - lastMotionTime <= 40L) {
                                        tracker.calculateVelocity()
                                    } else {
                                        androidx.compose.ui.unit.Velocity.Zero
                                    }
                                    val vx = if (vel.x * lastVelX > 0f) vel.x else lastVelX
                                    val vy = if (vel.y * lastVelY > 0f) vel.y else lastVelY
                                    when (axis) {
                                        CalendarDragAxis.HORIZONTAL_WEEK -> {
                                            val open = when {
                                                vx < -300f -> false
                                                vx > 300f -> true
                                                else -> curWeek >= 0.5f
                                            }
                                            if ((open && curWeek < 0.99f) || (!open && curWeek > 0.01f)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            settleWeek(open, (vx / weekRangePx).coerceIn(-4f, 4f))
                                        }
                                        CalendarDragAxis.VERTICAL_MONTH -> {
                                            val open = when {
                                                vy < -300f -> false
                                                vy > 300f -> true
                                                else -> curMonth >= 0.42f
                                            }
                                            if ((open && curMonth < 0.99f) || (!open && curMonth > 0.01f)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            settleMonth(open, (vy / monthRangePx).coerceIn(-4f, 4f))
                                        }
                                        CalendarDragAxis.HORIZONTAL_PAGE -> {
                                            val delta = when {
                                                vx < -450f || curPageX < -pageThresholdPx -> 1
                                                vx > 450f || curPageX > pageThresholdPx -> -1
                                                else -> 0
                                            }
                                            if (delta != 0) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            settleMonthPage(delta, size.width.toFloat().coerceAtLeast(1f), vx)
                                        }
                                    }
                                }
                                break
                            }

                            val moveX = change.position.x - change.previousPosition.x
                            val moveY = change.position.y - change.previousPosition.y
                            val dt = (change.uptimeMillis - lastSampleTime).coerceAtLeast(8L)
                            if (abs(moveX) >= 1f || abs(moveY) >= 1f) {
                                if (axis == CalendarDragAxis.VERTICAL_MONTH && moveY * lastVelY < 0f) {
                                    tracker.resetTracking()
                                    tracker.addPosition(lastSampleTime, change.previousPosition)
                                } else if ((axis == CalendarDragAxis.HORIZONTAL_WEEK || axis == CalendarDragAxis.HORIZONTAL_PAGE) &&
                                    moveX * lastVelX < 0f
                                ) {
                                    tracker.resetTracking()
                                    tracker.addPosition(lastSampleTime, change.previousPosition)
                                }
                                lastVelX = moveX * 1000f / dt
                                lastVelY = moveY * 1000f / dt
                                lastMotionTime = change.uptimeMillis
                            }
                            tracker.addPointerInputChange(change)
                            lastSampleTime = change.uptimeMillis

                            if (axis == null) {
                                val delta = change.position - down.position
                                if (maxOf(abs(delta.x), abs(delta.y)) <= viewConfiguration.touchSlop) continue
                                val horizontal = abs(delta.x) > abs(delta.y)
                                val monthOpen = monthProgress.value >= 0.5f
                                axis = when {
                                    horizontal && monthOpen -> CalendarDragAxis.HORIZONTAL_PAGE
                                    horizontal -> CalendarDragAxis.HORIZONTAL_WEEK
                                    !horizontal && delta.y > 0f && !monthOpen -> CalendarDragAxis.VERTICAL_MONTH
                                    !horizontal && delta.y < 0f && monthOpen -> CalendarDragAxis.VERTICAL_MONTH
                                    else -> null
                                } ?: break
                                calendarMotion?.cancel()
                                curWeek = weekProgress.value
                                curMonth = monthProgress.value
                                curPageX = monthPageOffset.value
                                lastX = change.position.x
                                lastY = change.position.y
                            }

                            change.consume()
                            when (axis) {
                                CalendarDragAxis.HORIZONTAL_WEEK -> {
                                    curWeek = (curWeek + (change.position.x - lastX) / weekRangePx).coerceIn(0f, 1f)
                                    lastX = change.position.x
                                    val next = curWeek
                                    calendarMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        weekProgress.snapTo(next)
                                    }
                                }
                                CalendarDragAxis.VERTICAL_MONTH -> {
                                    curMonth = (curMonth + (change.position.y - lastY) / monthRangePx).coerceIn(0f, 1f)
                                    lastY = change.position.y
                                    val next = curMonth
                                    calendarMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        monthProgress.snapTo(next)
                                    }
                                }
                                CalendarDragAxis.HORIZONTAL_PAGE -> {
                                    curPageX = (curPageX + (change.position.x - lastX))
                                        .coerceIn(-size.width * 0.5f, size.width * 0.5f)
                                    lastX = change.position.x
                                    val next = curPageX
                                    calendarMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        monthPageOffset.snapTo(next)
                                    }
                                }
                            }
                        }
                    } finally {
                        if (axis != null && !released) {
                            when (axis) {
                                CalendarDragAxis.HORIZONTAL_WEEK -> settleWeek(curWeek >= 0.5f)
                                CalendarDragAxis.VERTICAL_MONTH -> settleMonth(curMonth >= 0.5f)
                                CalendarDragAxis.HORIZONTAL_PAGE -> settleMonthPage(0, size.width.toFloat().coerceAtLeast(1f))
                            }
                        }
                    }
                }
            },
    ) {
        GlassSectionLabel(
            text = headerLabel,
            modifier = Modifier
                .padding(start = 6.dp)
                .then(
                    if (monthOffset != 0) Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        monthOffset = 0
                    } else Modifier,
                ),
            color = GlassColors.TextPrimary.copy(alpha = 0.62f),
        )
        Spacer(Modifier.height(10.dp))

        val collapsedHeight = 70.dp
        val fullMonthHeight = 24.dp + 48.dp * monthWeeks.size
        val containerHeight = lerp(collapsedHeight, fullMonthHeight, mp)

        Box(
            Modifier
                .fillMaxWidth()
                .height(containerHeight)
                .clipToBounds(),
        ) {
            if (mp < 0.85f) {
                val effectiveWeek = maxOf(wp, mp)
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                CollapsedWeekStrip(
                    monday = monday,
                    today = today,
                    locale = locale,
                    weekExpansion = effectiveWeek,
                    eventDots = eventDots,
                    onClickDate = onOpenCalendarDate,
                    modifier = Modifier.graphicsLayer {
                        alpha = (1f - mp * 1.4f).coerceIn(0f, 1f)
                    },
                )
            }
            if (mp > 0.05f) {
                val monthAlpha = ((mp - 0.10f) / 0.90f).coerceIn(0f, 1f)
                FullMonthGrid(
                    month = displayedMonth,
                    weeks = monthWeeks,
                    today = today,
                    locale = locale,
                    eventDots = eventDots,
                    onClickDate = onOpenCalendarDate,
                    modifier = Modifier.graphicsLayer {
                        alpha = monthAlpha
                        translationX = monthPageOffset.value
                        translationY = (1f - mp) * -10.dp.toPx()
                    },
                )
            }
        }
    }
}

private fun Modifier.todayDayBadge(): Modifier = this
    .background(GlassColors.Accent.copy(alpha = 0.09f), GlassShapes.Pill)
    .border(1.dp, Color.White.copy(alpha = 0.22f), GlassShapes.Pill)

@Composable
private fun CalendarEventDots(colors: List<Int>, alpha: Float = 1f) {
    Row(
        modifier = Modifier.height(5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        colors.take(3).forEach { colorInt ->
            Box(
                Modifier
                    .size(4.dp)
                    .background(Color(colorInt).copy(alpha = 0.92f * alpha), CircleShape),
            )
        }
    }
}

@Composable
private fun CollapsedWeekStrip(
    monday: LocalDate,
    today: LocalDate,
    locale: Locale,
    weekExpansion: Float,
    eventDots: Map<LocalDate, List<Int>>,
    onClickDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayIndex = (today.dayOfWeek.value - 1).coerceIn(0, 6)
    BoxWithConstraints(modifier.fillMaxWidth().height(70.dp)) {
        val cellWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth / 7f).toPx() }
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                val date = monday.plusDays(index.toLong())
                val isToday = date == today
                val dots = eventDots[date].orEmpty()
                Box(
                    Modifier
                        .weight(1f)
                        .height(70.dp)
                        .graphicsLayer {
                            if (isToday) {
                                // Slide active day smoothly to the left edge when collapsing to minimal mode.
                                translationX = -todayIndex * cellWidthPx * (1f - weekExpansion)
                            } else {
                                alpha = weekExpansion
                                val s = 0.82f + 0.18f * weekExpansion
                                scaleX = s
                                scaleY = s
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .width(40.dp)
                            .then(if (isToday) Modifier.todayDayBadge() else Modifier)
                            .clip(GlassShapes.Pill)
                            .clickable(enabled = isToday || weekExpansion > 0.5f) { onClickDate(date) }
                            .padding(vertical = 8.dp)
                            .clearAndSetSemantics {
                                contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))
                                selected = isToday
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            date.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                            color = if (isToday) GlassColors.TextPrimary.copy(alpha = 0.82f)
                                else GlassColors.TextPrimary.copy(alpha = 0.52f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            date.dayOfMonth.toString(),
                            color = if (isToday) GlassColors.TextPrimary
                                else GlassColors.TextPrimary.copy(alpha = 0.78f),
                            fontSize = 15.sp,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Light,
                        )
                        CalendarEventDots(dots)
                    }
                }
            }
        }
    }
}

@Composable
private fun FullMonthGrid(
    month: YearMonth,
    weeks: List<LocalDate>,
    today: LocalDate,
    locale: Locale,
    eventDots: Map<LocalDate, List<Int>>,
    onClickDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(7) { index ->
                val dow = DayOfWeek.of(index + 1)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        dow.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                        color = GlassColors.TextPrimary.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        weeks.forEach { monday ->
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(7) { index ->
                    val date = monday.plusDays(index.toLong())
                    val isToday = date == today
                    val inMonth = YearMonth.from(date) == month
                    val dots = eventDots[date].orEmpty()
                    Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier
                                .clip(GlassShapes.Tile)
                                .clickable { onClickDate(date) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .then(if (isToday) Modifier.todayDayBadge() else Modifier)
                                    .clearAndSetSemantics {
                                        contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))
                                        selected = isToday
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    date.dayOfMonth.toString(),
                                    color = when {
                                        isToday -> GlassColors.TextPrimary
                                        inMonth -> GlassColors.TextPrimary.copy(alpha = 0.82f)
                                        else -> GlassColors.TextPrimary.copy(alpha = 0.26f)
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Light,
                                )
                            }
                            CalendarEventDots(dots, alpha = if (inMonth) 1f else 0.35f)
                        }
                    }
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

private data class SlotDrag(val slotIndex: Int, val centerInRoot: Offset, val aim: SlotAim?)

@Composable
private fun GestureSlotsCluster(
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

                        if (isEditing) {
                            var tileOrigin by remember { mutableStateOf(Offset.Zero) }
                            val cellDecoration = when {
                                isHoveredSwap -> Modifier.tintedGlass(GlassShapes.Tile, GlassColors.Accent, 1.15f)
                                isSelectedEdit -> Modifier
                                    .tintedGlass(GlassShapes.Tile, GlassColors.Accent, 0.75f)
                                    .border(1.5.dp, GlassColors.Accent.copy(alpha = 0.85f), GlassShapes.Tile)
                                else -> Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), GlassShapes.Tile)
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
                                                if (isSelectedEdit) GlassColors.Accent else GlassColors.TextPrimary.copy(alpha = 0.34f),
                                                CircleShape,
                                            ),
                                    )
                                } else {
                                    LauncherAppIcon(
                                        bitmap = resolvedBitmap,
                                        fallback = resolvedIcon,
                                        modifier = Modifier.size(if (isFolder) iconSize * 0.78f else iconSize),
                                        tint = if (isSelectedEdit) GlassColors.Accent else GlassColors.TextPrimary,
                                    )
                                }
                            }
                        } else if (slot.isEmpty && slot.iconId == null) {
                            Box(
                                Modifier.size(cellSize)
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
                            )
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
            val halfPx = with(androidx.compose.ui.platform.LocalDensity.current) { (cellSize / 2).toPx() }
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
                    .tintedGlass(GlassShapes.Tile, GlassColors.Accent, 1.15f),
                contentAlignment = Alignment.Center,
            ) {
                if (draggedSlot.isEmpty && draggedSlot.iconId == null) {
                    Box(Modifier.size(8.dp).background(GlassColors.Accent, CircleShape))
                } else {
                    LauncherAppIcon(
                        bitmap = ghostBitmap,
                        fallback = ghostIcon,
                        modifier = Modifier.size(if (isFolder) iconSize * 0.78f else iconSize),
                        tint = GlassColors.Accent,
                    )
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
) {
    val haptic = LocalHapticFeedback.current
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
    val tapPackage = slot.centerPackage ?: slot.primaryPackage

    fun triggerLaunchPulse() {
        scope.launch {
            launchPulse.snapTo(0.01f)
            launchPulse.animateTo(1f, tween(durationMillis = 240))
            launchPulse.snapTo(0f)
        }
    }

    fun tap() {
        if (slot.isEmpty) onEdit() else {
            triggerLaunchPulse()
            onLaunch(tapPackage, bounds)
        }
    }
    val tapCallback by rememberUpdatedState(::tap)
    val pulseCallback by rememberUpdatedState(::triggerLaunchPulse)

    Box(
        modifier = Modifier.size(cellSize)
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
                val maxPullPx = 10.dp.toPx()
                val pitchPx = 68.dp.toPx()
                val safePadPx = 37.dp.toPx()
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
                                        pulseCallback()
                                        specialItem.onTrigger()
                                    }
                                    pkg != null -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        pulseCallback()
                                        launchCallback(pkg, bounds)
                                    }
                                    !dragged && elapsed < SlotHoldMillis -> tapCallback()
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
        val activeScale = when {
            pulse > 0f -> 1f + 0.16f * (1f - pulse)
            pullOffset != Offset.Zero -> 1.07f
            else -> 1f
        }
        Box(
            Modifier.size(iconSize)
                .drawBehind {
                    if (pulse > 0f) {
                        val ringRadius = size.maxDimension * (0.48f + 0.44f * pulse)
                        val alpha = (1f - pulse) * 0.65f
                        drawCircle(
                            color = GlassColors.Accent.copy(alpha = alpha * 0.28f),
                            radius = ringRadius,
                        )
                        drawCircle(
                            color = GlassColors.Accent.copy(alpha = alpha),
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

@Composable
internal fun LauncherAppIcon(
    bitmap: ImageBitmap?,
    fallback: ImageVector,
    modifier: Modifier = Modifier,
    label: String? = null,
    tint: Color = GlassColors.TextPrimary,
) {
    if (bitmap != null) {
        Image(bitmap, contentDescription = label, modifier = modifier.clip(RoundedCornerShape(28)))
    } else {
        Icon(fallback, contentDescription = label, tint = tint, modifier = modifier)
    }
}

private fun Offset.slotDirection(): SlotDirection = when {
    abs(x) > abs(y) -> if (x < 0) SlotDirection.LEFT else SlotDirection.RIGHT
    else -> if (y < 0) SlotDirection.UP else SlotDirection.DOWN
}

private fun Offset.axisProjection(direction: SlotDirection): Float = when (direction) {
    SlotDirection.UP -> -y
    SlotDirection.DOWN -> y
    SlotDirection.LEFT -> -x
    SlotDirection.RIGHT -> x
    SlotDirection.CENTER -> 0f
}

private fun Offset.perpProjection(direction: SlotDirection): Float = when (direction) {
    SlotDirection.UP, SlotDirection.DOWN -> abs(x)
    SlotDirection.LEFT, SlotDirection.RIGHT -> abs(y)
    SlotDirection.CENTER -> 0f
}

internal fun ComposeRect.toAndroidRect(): Rect =
    Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

private data class PreviewItem(
    val aim: SlotAim,
    val label: String,
    val icon: ImageVector,
    val bitmap: ImageBitmap?,
    val badgeText: String? = null,
    val circularBitmap: Boolean = false,
)

@Composable
private fun DirectionalPreview(
    slot: GestureSlot,
    drag: SlotDrag,
    centerIcon: ImageVector,
    centerBitmap: ImageBitmap?,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    modifier: Modifier,
) {
    val lockedDirection = drag.aim?.direction
    val items = if (lockedDirection != null) {
        val specialType = slot.specialFor(lockedDirection)
        if (specialType != null) {
            specialItemsFor(specialType).mapIndexed { index, specialItem ->
                PreviewItem(
                    aim = SlotAim(lockedDirection, index),
                    label = specialItem.label,
                    icon = specialItem.icon ?: specialDirectionIcon(specialType),
                    bitmap = specialItem.bitmap,
                    badgeText = specialItem.badgeText,
                    circularBitmap = true,
                )
            }
        } else {
            slot.appsFor(lockedDirection).mapIndexed { index, pkg ->
                val app = appsByPackage[pkg]
                PreviewItem(
                    SlotAim(lockedDirection, index),
                    app?.label ?: pkg,
                    app?.let(iconFor) ?: PhosphorIcons.Regular.Folder,
                    app?.takeUnless(hasIconOverride)?.icon,
                )
            }
        }
    } else {
        emptyList()
    }
    val activeIndex = if (drag.aim != null) items.indexOfFirst { it.aim == drag.aim } else -1
    val bloom = remember(drag.slotIndex, lockedDirection) { Animatable(0f) }
    LaunchedEffect(drag.slotIndex, lockedDirection) {
        if (lockedDirection != null) {
            bloom.snapTo(0f)
            bloom.animateTo(
                1f,
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
            )
        }
    }
    val bloomProgress = bloom.value.coerceIn(0f, 1f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    Layout(
        modifier = modifier.onGloballyPositioned { origin = it.positionInRoot() },
        content = {
            Box(
                Modifier.size(44.dp).glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                LauncherAppIcon(centerBitmap, centerIcon, Modifier.size(30.dp))
            }
            items.forEachIndexed { index, item ->
                val active = index == activeIndex
                val itemScale = (0.68f + 0.32f * bloomProgress) * (if (active) 1.15f else 1f)
                Box(
                    Modifier.size(48.dp)
                        .graphicsLayer {
                            alpha = bloomProgress
                            scaleX = itemScale
                            scaleY = itemScale
                        }
                        .then(if (active) Modifier.luminousGlow() else Modifier)
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.93f))
                        .then(if (active) Modifier.tintedGlass(GlassShapes.Pill, GlassColors.Accent) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        item.bitmap != null && item.circularBitmap -> {
                            Image(
                                bitmap = item.bitmap,
                                contentDescription = item.label,
                                modifier = Modifier.size(38.dp).clip(CircleShape),
                            )
                        }
                        item.badgeText != null -> {
                            Text(
                                text = item.badgeText,
                                color = if (active) GlassColors.Accent else GlassColors.TextPrimary,
                                fontSize = if (item.badgeText.length <= 2) 14.sp else 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                        else -> {
                            LauncherAppIcon(
                                item.bitmap,
                                item.icon,
                                modifier = Modifier.size(if (item.bitmap == null) 26.dp else 36.dp),
                                label = item.label,
                                tint = if (active) GlassColors.Accent else GlassColors.TextPrimary,
                            )
                        }
                    }
                }
            }
            if (activeIndex >= 0) {
                Text(
                    items[activeIndex].label,
                    modifier = Modifier.widthIn(max = 170.dp)
                        .graphicsLayer { alpha = bloomProgress }
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.96f))
                        .tintedGlass(GlassShapes.Pill, GlassColors.Accent)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    color = GlassColors.TextPrimary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val padding = 10.dp.roundToPx().coerceAtMost(minOf(width, height) / 2)
        val placeables = measurables.map {
            it.measure(Constraints(maxWidth = width - 2 * padding, maxHeight = height - 2 * padding))
        }
        val anchor = drag.centerInRoot - origin
        val radius = 27.dp.toPx()
        val safePad = padding + radius
        val pitch = 68.dp.toPx()
        val chainLayout = if (lockedDirection != null && items.isNotEmpty()) {
            computeChainLayout(
                anchor = anchor,
                direction = lockedDirection,
                count = items.size,
                rootSize = IntSize(width, height),
                pitch = pitch,
                safePad = safePad,
            )
        } else {
            ChainLayout(emptyList(), false)
        }
        val centers = listOf(anchor) + chainLayout.centers

        layout(width, height) {
            centers.forEachIndexed { index, targetPoint ->
                val point = if (index == 0) targetPoint else lerp(anchor, targetPoint, bloomProgress)
                val pill = placeables[index]
                pill.place(
                    (point.x - pill.width / 2f).roundToInt().coerceIn(padding, width - padding - pill.width),
                    (point.y - pill.height / 2f).roundToInt().coerceIn(padding, height - padding - pill.height),
                    zIndex = if (index == activeIndex + 1 && activeIndex >= 0) 1f else 0f,
                )
            }
            if (activeIndex >= 0) {
                val label = placeables.last()
                val point = lerp(anchor, centers[activeIndex + 1], bloomProgress)
                val itemCenters = centers.drop(1)
                val isSingleColumn = itemCenters.all { abs(it.x - itemCenters.first().x) < 12f }
                val placeBeside = lockedDirection == SlotDirection.UP && isSingleColumn
                val labelX = if (placeBeside) {
                    val gap = 12.dp.toPx()
                    if (point.x < width / 2f) point.x + radius + gap
                    else point.x - radius - gap - label.width
                } else {
                    point.x - label.width / 2f
                }
                val labelY = if (placeBeside) {
                    point.y - label.height / 2f
                } else {
                    val highestItemY = itemCenters.minOf { lerp(anchor, it, bloomProgress).y }
                    val topRefY = if (lockedDirection == SlotDirection.DOWN && chainLayout.isWrapped) {
                        minOf(highestItemY, anchor.y)
                    } else {
                        highestItemY
                    }
                    topRefY - radius - label.height - 12.dp.toPx()
                }
                label.place(
                    labelX.roundToInt().coerceIn(padding, width - padding - label.width),
                    labelY.roundToInt().coerceIn(padding, height - padding - label.height),
                    zIndex = 2f,
                )
            }
        }
    }
}

private data class ChainLayout(
    val centers: List<Offset>,
    val isWrapped: Boolean,
)

/**
 * Shared chain geometry used by BOTH touch aiming ([GestureSlotTile]) and rendering ([DirectionalPreview]),
 * so wrapped edge chains (such as bottom-row DOWN) match visual icon positions 1:1.
 */
private fun computeChainLayout(
    anchor: Offset,
    direction: SlotDirection,
    count: Int,
    rootSize: IntSize,
    pitch: Float,
    safePad: Float,
): ChainLayout {
    if (count <= 0 || direction == SlotDirection.CENTER) return ChainLayout(emptyList(), false)
    val step = when (direction) {
        SlotDirection.LEFT -> Offset(-pitch, 0f)
        SlotDirection.RIGHT -> Offset(pitch, 0f)
        SlotDirection.UP -> Offset(0f, -pitch)
        SlotDirection.DOWN -> Offset(0f, pitch)
        SlotDirection.CENTER -> Offset.Zero
    }
    val straight = List(count) { i -> anchor + step * (i + 1).toFloat() }
    if (rootSize.width <= 0 || rootSize.height <= 0) return ChainLayout(straight, false)

    val edgeX = safePad.coerceAtMost(rootSize.width / 2f)
    val edgeY = safePad.coerceAtMost(rootSize.height / 2f)
    val safe = ComposeRect(edgeX, edgeY, rootSize.width - edgeX, rootSize.height - edgeY)

    if (straight.all { it in safe }) {
        return ChainLayout(straight, isWrapped = false)
    }

    return when (direction) {
        SlotDirection.DOWN, SlotDirection.UP -> {
            // Not enough vertical room: lay out in a single clean horizontal row expanding inward.
            val rowY = (anchor.y + step.y).coerceIn(safe.top, safe.bottom)
            val expandDir = if (anchor.x > rootSize.width / 2f) -1f else 1f
            val rowPitch = if (count > 1) {
                (safe.width / (count - 1)).coerceAtMost(pitch)
            } else {
                pitch
            }
            val span = (count - 1) * rowPitch
            var startX = anchor.x.coerceIn(safe.left, safe.right)
            val endX = startX + expandDir * span
            if (endX < safe.left) startX = (safe.left + span).coerceAtMost(safe.right)
            if (endX > safe.right) startX = (safe.right - span).coerceAtLeast(safe.left)
            val centers = List(count) { i ->
                Offset((startX + expandDir * rowPitch * i).coerceIn(safe.left, safe.right), rowY)
            }
            ChainLayout(centers, isWrapped = true)
        }
        SlotDirection.LEFT, SlotDirection.RIGHT -> {
            // Not enough horizontal room: extend horizontally as far as fits, then bend cleanly UP.
            val centers = mutableListOf<Offset>()
            var lastX = anchor.x
            var turnedUp = false
            var upStep = 0
            for (i in 0 until count) {
                if (!turnedUp) {
                    val candidateX = anchor.x + step.x * (i + 1).toFloat()
                    if (candidateX in safe.left..safe.right) {
                        lastX = candidateX
                        centers += Offset(candidateX, anchor.y.coerceIn(safe.top, safe.bottom))
                        continue
                    } else {
                        turnedUp = true
                        if (i == 0) {
                            lastX = candidateX.coerceIn(safe.left, safe.right)
                            centers += Offset(lastX, anchor.y.coerceIn(safe.top, safe.bottom))
                            continue
                        }
                    }
                }
                upStep += 1
                val y = (anchor.y - pitch * upStep).coerceIn(safe.top, safe.bottom)
                centers += Offset(lastX, y)
            }
            ChainLayout(centers, isWrapped = true)
        }
        SlotDirection.CENTER -> ChainLayout(emptyList(), false)
    }
}

@Composable
private fun HomeSearchHint(onOpenSearch: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(GlassShapes.Pill)
            .clickable(onClickLabel = "Open search", onClick = onOpenSearch)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            PhosphorIcons.Regular.MagnifyingGlass,
            contentDescription = null,
            tint = GlassColors.TextPrimary.copy(alpha = 0.44f),
            modifier = Modifier.size(13.dp),
        )
        Text(
            "Swipe up to search",
            color = GlassColors.TextPrimary.copy(alpha = 0.44f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 0.4.sp,
        )
    }
}
