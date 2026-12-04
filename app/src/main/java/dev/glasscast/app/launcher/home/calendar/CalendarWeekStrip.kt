package dev.glasscast.app.launcher.home.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

/** Minimal (active day slid to the left edge) ↔ full 1-week strip, driven by [weekExpansion]. */
@Composable
internal fun CollapsedWeekStrip(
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
        val cellWidthPx = with(LocalDensity.current) { (maxWidth / 7f).toPx() }
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                val date = monday.plusDays(index.toLong())
                val isToday = date == today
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
                    CalendarDayPill(
                        date = date,
                        isToday = isToday,
                        locale = locale,
                        dots = eventDots[date].orEmpty(),
                        clickable = isToday || weekExpansion > 0.5f,
                        onClick = { onClickDate(date) },
                    )
                }
            }
        }
    }
}
