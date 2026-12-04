package dev.glasscast.app.launcher.folderedit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.glasscast.app.core.icons.PhosphorCatalog
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.tintWash

/** Borderless 6-column grid of every Phosphor folder icon; the chosen one sits on a tint pill. */
@Composable
internal fun FolderIconPicker(
    selectedId: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = LocalGlassTint.current.color
    LazyVerticalGrid(
        columns = GridCells.Fixed(6),
        modifier = modifier.fillMaxWidth().heightIn(max = 380.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(PhosphorCatalog.all, key = { it.id }) { icon ->
            val chosen = icon.id == selectedId
            Box(
                Modifier
                    .height(48.dp)
                    .clip(GlassShapes.Pill)
                    .then(if (chosen) Modifier.tintWash(GlassShapes.Pill) else Modifier)
                    .selectable(selected = chosen, role = Role.RadioButton) { onPick(icon.id) }
                    .semantics { contentDescription = icon.label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon.vector,
                    contentDescription = null,
                    tint = if (chosen) tint else GlassColors.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
