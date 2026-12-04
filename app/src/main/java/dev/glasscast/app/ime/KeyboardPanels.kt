package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ClipboardText
import com.adamglin.phosphoricons.regular.Lightning
import com.adamglin.phosphoricons.regular.MagicWand
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.X
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.ClipItem
import dev.glasscast.app.core.Snippet
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.glassSurface
import dev.glasscast.app.ui.theme.tintWash

internal enum class ImePanelMode { NONE, CAST, CLIPBOARD, SNIPPETS, AI }

/** Floating strip shown for the 150ms hold popup and deep-drag symbol overlay. */
@Composable
internal fun KeyOverlayStrip(overlay: KeyOverlayState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .glassSurface(GlassShapes.Pill, Color(0xF0161B29))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = overlay.title,
            color = GlassColors.TextSubtle,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(6.dp))
        overlay.options.forEachIndexed { idx, opt ->
            val selected = idx == overlay.selectedIndex
            Box(
                modifier = Modifier
                    .then(
                        if (selected) Modifier.tintWash(GlassShapes.Pill)
                        else Modifier.clip(GlassShapes.Pill),
                    )
                    .padding(horizontal = 11.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = opt,
                    color = if (selected) LocalGlassTint.current.color else GlassColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/** Minimal tool chips (Cast / Clip / Snip / AI) plus the live gesture status pill. */
@Composable
internal fun KeyboardToolbar(
    panelMode: ImePanelMode,
    statusLabel: String?,
    onToggle: (ImePanelMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarChip("Cast", PhosphorIcons.Regular.Sparkle, ImePanelMode.CAST, LocalGlassTint.current.color, panelMode, onToggle)
        ToolbarChip("Clip", PhosphorIcons.Regular.ClipboardText, ImePanelMode.CLIPBOARD, LocalGlassTint.current.color, panelMode, onToggle)
        ToolbarChip("Snip", PhosphorIcons.Regular.Lightning, ImePanelMode.SNIPPETS, LocalGlassTint.current.color, panelMode, onToggle)
        ToolbarChip("AI", PhosphorIcons.Regular.MagicWand, ImePanelMode.AI, LocalGlassTint.current.color, panelMode, onToggle)
        Spacer(Modifier.weight(1f))
        if (statusLabel != null) {
            Text(
                text = statusLabel,
                color = LocalGlassTint.current.color,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .tintWash(GlassShapes.Pill, 0.7f)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ToolbarChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    mode: ImePanelMode,
    accent: Color,
    current: ImePanelMode,
    onToggle: (ImePanelMode) -> Unit,
) {
    val active = current == mode
    GlassChip(
        label = label,
        onClick = { onToggle(mode) },
        selected = active,
        accent = accent,
        leading = icon,
        compact = true,
        labelColor = if (active) accent else GlassColors.TextMuted,
    )
}

@Composable
internal fun CastPanel(
    query: String,
    results: List<CastResult>,
    onClear: () -> Unit,
    onResult: (CastResult) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .glassSurface(GlassShapes.Card, GlassColors.Card)
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = query.ifEmpty { "Type calc (25*4), clip, snippet, app…" },
                color = if (query.isEmpty()) GlassColors.TextSubtle else LocalGlassTint.current.color,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(GlassShapes.Pill)
                        .background(GlassColors.Card)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(PhosphorIcons.Regular.X, "Clear", tint = GlassColors.TextMuted, modifier = Modifier.size(13.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 128.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(results.take(5)) { res ->
                InlineCastItem(result = res, onClick = { onResult(res) })
            }
        }
    }
}

@Composable
private fun InlineCastItem(result: CastResult, onClick: () -> Unit) {
    val (title, badge) = when (result) {
        is CastResult.Calculation -> "= ${result.answer}" to "Insert"
        is CastResult.SnippetMatch -> "${result.snippet.keyword} · ${result.preview}" to "Snippet"
        is CastResult.ClipboardMatch -> result.item.text to "Paste"
        is CastResult.AppMatch -> result.app.label to "Open"
        is CastResult.SystemAction -> result.title to "Action"
        is CastResult.WebSearch -> result.query to "Web"
    }
    val isCalc = result is CastResult.Calculation
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(GlassShapes.Tile)
            .background(GlassColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = if (isCalc) LocalGlassTint.current.color else GlassColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (isCalc) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = badge, color = GlassColors.TextSubtle, fontSize = 11.sp)
    }
}

@Composable
internal fun ClipboardPanel(clips: List<ClipItem>, onPick: (ClipItem) -> Unit) {
    PanelScrollRow {
        if (clips.isEmpty()) {
            Text(
                text = "Clipboard history is empty",
                color = GlassColors.TextSubtle,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        } else {
            clips.take(10).forEach { clip ->
                PanelTile(clip.text, onClick = { onPick(clip) }, fixedWidth = true)
            }
        }
    }
}

@Composable
internal fun SnippetsPanel(snippets: List<Snippet>, onPick: (Snippet) -> Unit) {
    PanelScrollRow {
        snippets.forEach { snip ->
            PanelTile("${snip.keyword} · ${snip.title}", onClick = { onPick(snip) })
        }
    }
}

@Composable
private fun PanelScrollRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content()
    }
}

@Composable
private fun PanelTile(text: String, onClick: () -> Unit, fixedWidth: Boolean = false) {
    Box(
        modifier = Modifier
            .glassSurface(GlassShapes.Tile, GlassColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            color = GlassColors.TextPrimary.copy(alpha = 0.9f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fixedWidth) Modifier.width(140.dp) else Modifier.widthIn(max = 220.dp),
        )
    }
}
