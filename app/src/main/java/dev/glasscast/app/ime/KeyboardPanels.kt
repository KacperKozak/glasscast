package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.Icon
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.X
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.semantics.Role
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
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.ClipItem
import dev.glasscast.app.core.Snippet
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.tintWash

internal enum class ImePanelMode { NONE, CAST, CLIPBOARD, SNIPPETS, AI }

/**
 * Hold / deep-drag picker as a small bubble right above the pressed key (not a full-width strip).
 * [hostOrigin] is the keyboard root's position in root coordinates; the bubble is clamped inside it.
 */
@Composable
internal fun KeyOverlayBubble(overlay: KeyOverlayState, hostOrigin: Offset, modifier: Modifier) {
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    val accent = LocalGlassTint.current.color
    Layout(
        modifier = modifier,
        content = {
            Row(
                modifier = Modifier
                    .shadow(12.dp, GlassShapes.Key)
                    .clip(GlassShapes.Key)
                    .background(Color(0xFF232A3A))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                overlay.options.forEachIndexed { idx, opt ->
                    val selected = idx == overlay.selectedIndex
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 42.dp)
                            .clip(GlassShapes.Token)
                            .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = opt,
                            color = if (selected) accent else GlassColors.TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val key = overlay.anchor.translate(-hostOrigin)
        layout(constraints.maxWidth, constraints.maxHeight) {
            // First option sits over the key; dragging right walks along the row.
            val x = (key.left.toInt() - 4.dp.roundToPx())
                .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
            val y = (key.top.toInt() - placeable.height - gap).coerceAtLeast(0)
            placeable.place(x, y)
        }
    }
}

/** Height of the tab row. */
internal val ToolbarHeight = 44.dp

/** Flat tile fill used by every panel surface: no rim, no gloss. */
internal val PanelFill = Color(0x0DFFFFFF)

private data class ImeTab(val mode: ImePanelMode, val label: String)

/** Type sits in the middle so going back to typing is always one thumb-tap away. */
private val IME_TABS = listOf(
    ImeTab(ImePanelMode.CAST, "Cast"),
    ImeTab(ImePanelMode.CLIPBOARD, "Clip"),
    ImeTab(ImePanelMode.NONE, "Type"),
    ImeTab(ImePanelMode.SNIPPETS, "Snip"),
    ImeTab(ImePanelMode.AI, "AI"),
)

/** Text-only tabs with a soft pill that springs under the active one. The row never changes shape. */
@Composable
internal fun KeyboardTabs(current: ImePanelMode, onSelect: (ImePanelMode) -> Unit) {
    val accent = LocalGlassTint.current.color
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(ToolbarHeight),
    ) {
        val tabWidth = maxWidth / IME_TABS.size
        val index = IME_TABS.indexOfFirst { it.mode == current }.coerceAtLeast(0)
        val indicatorX by animateDpAsState(
            targetValue = tabWidth * index,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "Tab indicator",
        )
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(tabWidth)
                .fillMaxHeight()
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .clip(GlassShapes.Pill)
                .background(accent.copy(alpha = 0.13f)),
        )
        Row(Modifier.fillMaxSize()) {
            IME_TABS.forEach { tab ->
                val selected = tab.mode == current
                val color by animateColorAsState(
                    targetValue = if (selected) accent else GlassColors.TextMuted,
                    animationSpec = tween(180),
                    label = "Tab label",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) { onSelect(tab.mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = color,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Blinking text cursor for the keyboard's own input fields (Cast, re-prompt). */
@Composable
internal fun BlinkingCaret(color: Color = LocalGlassTint.current.color) {
    val blink = rememberInfiniteTransition(label = "Caret")
    val alpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1000
                1f at 0
                1f at 500
                0f at 520
                0f at 980
            },
        ),
        label = "Caret alpha",
    )
    Box(
        Modifier
            .width(2.dp)
            .height(18.dp)
            .graphicsLayer { this.alpha = alpha }
            .background(color, GlassShapes.Pill),
    )
}

/** Round ✕ at the right end of an input bar. */
@Composable
internal fun BarCloseButton(onClick: () -> Unit, description: String) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(GlassShapes.Pill)
            .background(PanelFill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(PhosphorIcons.Regular.X, description, tint = GlassColors.TextMuted, modifier = Modifier.size(17.dp))
    }
}

/**
 * Cast takes over the tab row: a wide field in the middle (query, then results inline),
 * ✕ on the right. The keys below stay full size. Enter picks the first result.
 */
@Composable
internal fun CastBar(
    query: String,
    results: List<CastResult>,
    onResult: (CastResult) -> Unit,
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
        Row(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(GlassShapes.Pill)
                .background(PanelFill)
                .padding(start = 14.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (query.isEmpty()) {
                BlinkingCaret()
                Text(
                    text = "Cast: calc, clip, snippet, app…",
                    color = GlassColors.TextSubtle,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(
                    text = query,
                    color = accent,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
                BlinkingCaret()
                Spacer(Modifier.width(8.dp))
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (results.isEmpty()) {
                        item { Text("No matches", color = GlassColors.TextSubtle, fontSize = 12.sp, maxLines = 1) }
                    }
                    itemsIndexed(results.take(8)) { idx, res ->
                        CastResultChip(res, primary = idx == 0, onClick = { onResult(res) })
                    }
                }
            }
        }
        BarCloseButton(onClose, "Close Cast")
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
            .height(32.dp)
            .clip(GlassShapes.Pill)
            .background(if (primary) accent.copy(alpha = 0.14f) else PanelFill)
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
                    text = snip.title,
                    color = GlassColors.TextPrimary.copy(alpha = 0.92f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = snip.keyword,
                    color = GlassColors.TextSubtle,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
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
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
private fun PanelTile(onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(GlassShapes.Key)
            .background(PanelFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        content()
    }
}
