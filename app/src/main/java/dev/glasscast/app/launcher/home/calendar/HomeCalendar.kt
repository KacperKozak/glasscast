package dev.glasscast.app.launcher.home.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.lerp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassSectionLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Home calendar: week strip (minimal ↔ 1-week, horizontal drag), month grid (vertical drag) and
 * month paging (horizontal drag while open). Gestures run on [PointerEventPass.Initial] with
 * `requireUnconsumed = false` so they win over the clickable day cells.
 */
private enum class CalendarDragAxis { HORIZONTAL_WEEK, VERTICAL_MONTH, HORIZONTAL_PAGE }

@Composable
internal fun HomeCalendar(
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
                                        Velocity.Zero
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
