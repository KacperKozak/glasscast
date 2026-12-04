package dev.glasscast.app.launcher.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.SegmentedTextRow
import dev.glasscast.app.ui.theme.SettingsRow

/** Folder grid preset, folder editing, wallpaper and the default-launcher shortcut. */
@Composable
internal fun HomeSection(
    gridPreset: GridPreset,
    onSelectGrid: (GridPreset) -> Unit,
    onEditFolders: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenDefaultLauncher: () -> Unit,
) {
    val presets = GridPreset.entries
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionLabel("Home")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SettingsInset, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Grid", color = GlassColors.TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
            SegmentedTextRow(
                options = presets.map { it.label },
                selectedIndex = presets.indexOf(gridPreset),
                onSelect = { onSelectGrid(presets[it]) },
                compact = true,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            )
        }
        Column(Modifier.padding(horizontal = SettingsRowInset)) {
            SettingsRow("Edit folders", onClick = onEditFolders, trailing = { NavCaret() })
            SettingsRow("Wallpaper", onClick = onOpenWallpaper, trailing = { NavCaret() })
            SettingsRow(
                "Default launcher",
                subtitle = "Make GlassCast your Home app",
                onClick = onOpenDefaultLauncher,
                trailing = { NavCaret() },
            )
        }
    }
}
