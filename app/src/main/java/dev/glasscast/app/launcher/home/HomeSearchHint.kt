package dev.glasscast.app.launcher.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes

/** Minimal bottom "Swipe up to search" hint shown below the folder grid. */
@Composable
internal fun HomeSearchHint(onOpenSearch: () -> Unit, modifier: Modifier = Modifier) {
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

/** Grid preset chips that replace the search hint while editing folders. */
@Composable
internal fun InlineGridPresetRow(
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
