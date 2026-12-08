package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import dev.glasscast.app.ui.theme.hairline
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

/** Size of the close button; big enough to hit without looking. */
internal val PanelCloseSize = 40.dp

/** Height of the toolbar row. Fixed so Cast / re-prompt bars never resize the keyboard. */
internal val ToolbarHeight = 44.dp

/** Round X button that closes the open panel (Back can't be relied on inside an IME). */
@Composable
internal fun PanelCloseButton(onClick: () -> Unit, description: String = "Close") {
    Box(
        modifier = Modifier
            .size(PanelCloseSize)
            .clip(GlassShapes.Pill)
            .background(GlassColors.KeyActionBg)
            .hairline(GlassShapes.Pill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(PhosphorIcons.Regular.X, description, tint = GlassColors.TextPrimary, modifier = Modifier.size(18.dp))
    }
}

/** Tool chips (Cast / Clip / Snip / AI) stretched across the row, plus a close button while a panel is open. */
@Composable
internal fun KeyboardToolbar(
    panelMode: ImePanelMode,
    statusLabel: String?,
    onToggle: (ImePanelMode) -> Unit,
    onClose: () -> Unit,
) {
    val accent = LocalGlassTint.current.color
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ToolbarHeight)
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarChip("Cast", PhosphorIcons.Regular.Sparkle, ImePanelMode.CAST, accent, panelMode, onToggle)
        ToolbarChip("Clip", PhosphorIcons.Regular.ClipboardText, ImePanelMode.CLIPBOARD, accent, panelMode, onToggle)
        ToolbarChip("Snip", PhosphorIcons.Regular.Lightning, ImePanelMode.SNIPPETS, accent, panelMode, onToggle)
        ToolbarChip("AI", PhosphorIcons.Regular.MagicWand, ImePanelMode.AI, accent, panelMode, onToggle)
        when {
            panelMode != ImePanelMode.NONE -> PanelCloseButton(onClose)
            statusLabel != null -> Text(
                text = statusLabel,
                color = accent,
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
private fun RowScope.ToolbarChip(
    label: String,
    icon: ImageVector,
    mode: ImePanelMode,
    accent: Color,
    current: ImePanelMode,
    onToggle: (ImePanelMode) -> Unit,
) {
    val active = current == mode
    Row(
        modifier = Modifier
            .weight(1f)
            .height(36.dp)
            .then(
                if (active) Modifier.tintWash(GlassShapes.Pill, 0.85f, color = accent)
                else Modifier.clip(GlassShapes.Pill).hairline(GlassShapes.Pill),
            )
            .clickable(role = Role.Tab) { onToggle(mode) },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (active) accent else GlassColors.TextMuted
        Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp))
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * Cast lives inside the toolbar row: close, the typed query, then results as chips.
 * The keys stay below, so the keyboard keeps its size. Enter picks the first result.
 */
@Composable
internal fun CastBar(
    query: String,
    results: List<CastResult>,
    onClose: () -> Unit,
    onResult: (CastResult) -> Unit,
) {
    val accent = LocalGlassTint.current.color
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ToolbarHeight)
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelCloseButton(onClose, "Close Cast")
        Row(
            modifier = Modifier
                .widthIn(min = 64.dp, max = 132.dp)
                .height(36.dp)
                .tintWash(GlassShapes.Pill, 0.6f)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(PhosphorIcons.Regular.Sparkle, null, tint = accent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = query.ifEmpty { "Cast…" },
                color = if (query.isEmpty()) GlassColors.TextSubtle else accent,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (results.isEmpty()) {
                item {
                    Text(
                        text = if (query.isEmpty()) "calc, clip, snippet, app" else "No matches",
                        color = GlassColors.TextSubtle,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
            }
            itemsIndexed(results.take(8)) { idx, res ->
                CastResultChip(res, primary = idx == 0, onClick = { onResult(res) })
            }
        }
    }
}

@Composable
private fun CastResultChip(result: CastResult, primary: Boolean, onClick: () -> Unit) {
    val title = when (result) {
        is CastResult.Calculation -> "= ${result.answer}"
        is CastResult.SnippetMatch -> "${result.snippet.keyword} · ${result.preview}"
        is CastResult.ClipboardMatch -> result.item.text
        is CastResult.AppMatch -> "Open ${result.app.label}"
        is CastResult.SystemAction -> result.title
        is CastResult.WebSearch -> result.query
    }
    val accent = LocalGlassTint.current.color
    Box(
        modifier = Modifier
            .height(36.dp)
            .then(
                if (primary) Modifier.tintWash(GlassShapes.Pill, 0.85f, color = accent)
                else Modifier.clip(GlassShapes.Pill).background(GlassColors.Card),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = if (primary) accent else GlassColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
    }
}

/** Clipboard history filling the key area: two columns of multi-line tiles. */
@Composable
internal fun ClipboardPanel(clips: List<ClipItem>, modifier: Modifier, onPick: (ClipItem) -> Unit) {
    if (clips.isEmpty()) {
        PanelEmpty("Clipboard history is empty", modifier)
        return
    }
    PanelGrid(modifier) {
        items(clips) { clip ->
            PanelTile(onClick = { onPick(clip) }) {
                Text(
                    text = clip.text.trim(),
                    color = GlassColors.TextPrimary.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Snippets filling the key area: keyword on top, title below. */
@Composable
internal fun SnippetsPanel(snippets: List<Snippet>, modifier: Modifier, onPick: (Snippet) -> Unit) {
    if (snippets.isEmpty()) {
        PanelEmpty("No snippets yet", modifier)
        return
    }
    PanelGrid(modifier) {
        items(snippets) { snip ->
            PanelTile(onClick = { onPick(snip) }) {
                Text(
                    text = snip.keyword,
                    color = LocalGlassTint.current.color,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Text(
                    text = snip.title,
                    color = GlassColors.TextPrimary.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PanelEmpty(text: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, color = GlassColors.TextSubtle, fontSize = 13.sp)
    }
}

@Composable
private fun PanelGrid(modifier: Modifier, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KeyGap),
        verticalArrangement = Arrangement.spacedBy(KeyGap),
        content = content,
    )
}

@Composable
private fun PanelTile(onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .glassSurface(GlassShapes.Tile, GlassColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        content()
    }
}
