package dev.glasscast.app.launcher.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.GlassTint
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.TintSwatches
import dev.glasscast.app.ui.theme.tintWash

/** Accent tint: a live "today" pill preview, the six swatches, and the interactive Shader Lab. */
@Composable
internal fun AppearanceSection(
    selected: GlassTint,
    onSelect: (GlassTint) -> Unit,
    appearanceStore: AppearanceStore,
    isActive: Boolean,
) {
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionLabel("Appearance")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SettingsInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tint", color = GlassColors.TextPrimary, fontSize = 15.sp)
                Text(selected.name, color = GlassColors.TextSubtle, fontSize = 12.5.sp)
            }
            TodayPillPreview()
        }
        Spacer(Modifier.height(6.dp))
        TintSwatches(
            selected = selected,
            onSelect = onSelect,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = SettingsInset - 5.dp),
        )
        Spacer(Modifier.height(14.dp))
        ShaderLab(appearanceStore = appearanceStore, isActive = isActive)
    }
}

/** Miniature of the calendar's "today" pill, painted with the animated tint. */
@Composable
private fun TodayPillPreview() {
    val tint = LocalGlassTint.current.color
    Box(
        Modifier
            .tintWash(GlassShapes.Pill)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text("Today", color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
