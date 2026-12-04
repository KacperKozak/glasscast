package dev.glasscast.app.launcher.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.launcher.home.calendar.HomeCalendar
import dev.glasscast.app.launcher.state.OccupiedRegions
import dev.glasscast.app.launcher.state.occupies
import dev.glasscast.app.ui.theme.GlassColors
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** Editorial clock header (minute-aligned ticker) with the swipeable calendar beneath it. */
@Composable
internal fun HomeClock(
    eventDots: Map<LocalDate, List<Int>>,
    onRequestMonthDots: (LocalDate, LocalDate) -> Unit,
    onCalendarBlurChanged: (Float) -> Unit,
    onOpenCalendarDate: (LocalDate) -> Unit,
    occupiedRegions: OccupiedRegions,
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
        Box(Modifier.occupies(occupiedRegions, "calendar", inflate = 8.dp)) {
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
}
