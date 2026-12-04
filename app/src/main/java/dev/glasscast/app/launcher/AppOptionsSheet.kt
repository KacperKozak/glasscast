package dev.glasscast.app.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowCounterClockwise
import com.adamglin.phosphoricons.regular.PushPin
import com.adamglin.phosphoricons.regular.PushPinSlash
import com.adamglin.phosphoricons.regular.X
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.PhosphorCatalog
import dev.glasscast.app.core.icons.PhosphorIcon
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassIconBadge
import dev.glasscast.app.ui.theme.GhostIconButton
import dev.glasscast.app.ui.theme.HairlineDivider
import dev.glasscast.app.ui.theme.GlassSectionLabel
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.tintWash

@Composable
internal fun AppOptionsSheet(
    app: LaunchableApp,
    isFavorite: Boolean,
    selectedIcon: PhosphorIcon,
    hasOverride: Boolean,
    onToggleFavorite: () -> Unit,
    onChooseIcon: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(app.packageName) { mutableStateOf("") }
    val icons = remember(query) { PhosphorCatalog.search(query) }

    LauncherModal(onDismiss) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .launcherSheetSurface("App options", GlassShapes.Sheet)
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlassIconBadge(selectedIcon.vector, LocalGlassTint.current.color, size = 46.dp, iconSize = 24.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        app.label,
                        color = GlassColors.TextPrimary,
                        fontWeight = FontWeight.Normal,
                        fontSize = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(selectedIcon.label, color = GlassColors.TextMuted, fontSize = 12.sp, maxLines = 1)
                }
                GhostIconButton(PhosphorIcons.Regular.X, "Close app options", onClick = onDismiss, iconSize = 20.dp)
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassChip(
                    label = if (isFavorite) "Unpin favorite" else "Pin favorite",
                    onClick = onToggleFavorite,
                    selected = isFavorite,
                    leading = if (isFavorite) PhosphorIcons.Regular.PushPinSlash else PhosphorIcons.Regular.PushPin,
                )
                GlassChip(
                    label = "Reset icon",
                    onClick = { onChooseIcon(null) },
                    enabled = hasOverride,
                    leading = PhosphorIcons.Regular.ArrowCounterClockwise,
                )
            }

            HairlineDivider()
            GlassSectionLabel("Icon", Modifier.padding(start = 4.dp, top = 2.dp))
            GlassSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search Phosphor icons",
                label = "Search Phosphor icons",
            )

            if (icons.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No matching icons", color = GlassColors.TextMuted, fontSize = 14.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 66.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(icons, key = { it.id }) { icon ->
                        val selected = selectedIcon.id == icon.id
                        Column(
                            modifier = Modifier
                                .heightIn(min = 60.dp)
                                .then(
                                    if (selected) Modifier.tintWash(GlassShapes.Tile)
                                    else Modifier.clip(GlassShapes.Tile),
                                )
                                .selectable(selected, role = Role.RadioButton, onClick = { onChooseIcon(icon.id) })
                                .padding(horizontal = 4.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                        ) {
                            Icon(
                                icon.vector,
                                contentDescription = null,
                                tint = if (selected) LocalGlassTint.current.color else GlassColors.TextPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                icon.label,
                                color = if (selected) LocalGlassTint.current.color else GlassColors.TextMuted,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
