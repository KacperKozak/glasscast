package dev.glasscast.app.launcher.home.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.tintWash
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Active-day badge: tinted wash pill. */
internal fun Modifier.todayDayBadge(): Modifier = tintWash(GlassShapes.Pill, 0.9f)

private fun dayDescription(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))

/** Up to three colored event dots under a day number. */
@Composable
internal fun CalendarEventDots(colors: List<Int>, alpha: Float = 1f) {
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

/** Week-strip day pill: weekday letter + day number + dots; click opens the system calendar. */
@Composable
internal fun CalendarDayPill(
    date: LocalDate,
    isToday: Boolean,
    locale: Locale,
    dots: List<Int>,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(40.dp)
            .then(if (isToday) Modifier.todayDayBadge() else Modifier)
            .clip(GlassShapes.Pill)
            .clickable(enabled = clickable, onClick = onClick)
            .padding(vertical = 8.dp)
            .clearAndSetSemantics {
                contentDescription = dayDescription(date, locale)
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

/** Month-grid day cell: day number (badged when today) + dots; dimmed outside [inMonth]. */
@Composable
internal fun CalendarMonthDayCell(
    date: LocalDate,
    isToday: Boolean,
    inMonth: Boolean,
    locale: Locale,
    dots: List<Int>,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(GlassShapes.Tile)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .then(if (isToday) Modifier.todayDayBadge() else Modifier)
                .clearAndSetSemantics {
                    contentDescription = dayDescription(date, locale)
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
