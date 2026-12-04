package dev.glasscast.app.launcher.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.CaretRight
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassSectionLabel
import dev.glasscast.app.ui.theme.LocalGlassTint

/** Horizontal inset shared by every Settings section; matches the Home clock's 22dp start. */
internal val SettingsInset = 22.dp

/** SettingsRow already pads 4dp, so rows sit 4dp inside the section inset. */
internal val SettingsRowInset = SettingsInset - 4.dp

/** Tracked uppercase section label, aligned with the editorial title. */
@Composable
internal fun SettingsSectionLabel(text: String) {
    GlassSectionLabel(text, Modifier.padding(start = SettingsInset, end = SettingsInset, bottom = 6.dp))
}

/** Quiet caret for rows that navigate somewhere else. */
@Composable
internal fun NavCaret() {
    Icon(
        PhosphorIcons.Regular.CaretRight,
        contentDescription = null,
        tint = GlassColors.TextSubtle,
        modifier = Modifier.size(14.dp),
    )
}

/** Trailing status: a small dot (tinted when [active]) followed by a short word. */
@Composable
internal fun StatusTrailing(text: String, active: Boolean, showDot: Boolean = true) {
    val tint = LocalGlassTint.current.color
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showDot) {
            val dot = if (active) tint else GlassColors.TextSubtle
            Spacer(Modifier.size(6.dp).drawBehind { drawCircle(dot) })
        }
        Text(text, color = if (active) GlassColors.TextMuted else tint, fontSize = 13.sp)
    }
}
