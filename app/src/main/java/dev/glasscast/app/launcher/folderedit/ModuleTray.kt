package dev.glasscast.app.launcher.folderedit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.special.specialDirectionIcon
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.tintWash

/** Special modules that can take over a whole direction instead of an app chain. */
@Composable
internal fun ModuleTray(
    active: SpecialDirectionType?,
    onPick: (SpecialDirectionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = LocalGlassTint.current.color
    Row(
        modifier.fillMaxWidth().height(TrayRowHeight),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpecialDirectionType.entries.forEach { special ->
            val chosen = active == special
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(GlassShapes.Tile)
                    .then(if (chosen) Modifier.tintWash(GlassShapes.Tile) else Modifier)
                    .selectable(selected = chosen, role = Role.RadioButton) { onPick(special) }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    specialDirectionIcon(special),
                    contentDescription = null,
                    tint = if (chosen) tint else GlassColors.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.height(6.dp))
                // Explicit line heights: the inherited bodyLarge style carries a 24sp line height,
                // which pushed the subtitle past the tray's fixed height and clipped it.
                Text(
                    special.label,
                    color = GlassColors.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    special.subtitle,
                    color = GlassColors.TextMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
