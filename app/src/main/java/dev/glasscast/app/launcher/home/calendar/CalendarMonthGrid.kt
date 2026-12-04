package dev.glasscast.app.launcher.home.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.ui.theme.GlassColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Full month grid (weekday header + one row per Monday in [weeks]); paging offset is applied by the caller. */
@Composable
internal fun FullMonthGrid(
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
                    Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                        CalendarMonthDayCell(
                            date = date,
                            isToday = date == today,
                            inMonth = YearMonth.from(date) == month,
                            locale = locale,
                            dots = eventDots[date].orEmpty(),
                            onClick = { onClickDate(date) },
                        )
                    }
                }
            }
        }
    }
}
