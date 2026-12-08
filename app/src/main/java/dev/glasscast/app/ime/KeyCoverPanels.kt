package dev.glasscast.app.ime

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import com.adamglin.phosphoricons.regular.Keyboard
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.Backspace
import com.adamglin.phosphoricons.regular.SelectionAll
import com.adamglin.phosphoricons.Regular
import com.adamglin.PhosphorIcons
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint

/*
 * Panels that take the place of the letter rows (the spacebar row stays, so a running spacebar
 * gesture is never cut off) when there is more to show than the header strip can hold.
 */

/**
 * Drag right on the spacebar is taking predicted words, aimed like the folder chain on Home. Each
 * ending is one fixed row (likeliest at the bottom, by the thumb); the finger's offset moves a dot
 * over the rows and one ring glides to the block under it. Rows are laid out once and never move,
 * resize or re-order: only colours change, and new endings only fill empty rows.
 */
@Composable
internal fun AimPanel(accept: AcceptDrag, layout: AimLayout, aimPoint: () -> Offset?, modifier: Modifier = Modifier) {
    val accent = LocalGlassTint.current.color
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Block bounds in root px, mirrored as state so the ring can follow them.
    val rects = remember { mutableStateMapOf<Pair<Int, Int>, Rect>() }
    val density = LocalDensity.current
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                aimPoint()?.let { drawCircle(accent.copy(alpha = 0.7f), radius = 4.dp.toPx(), center = it - origin) }
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            for (slot in AIM_ROWS - 1 downTo 0) {
                AimRow(slot, accept, accent, Modifier.weight(1f)) { key, bounds ->
                    if (layout.blocks[key] != bounds) {
                        layout.blocks[key] = bounds
                        rects[key] = bounds
                    }
                }
            }
        }
        val target = rects[accept.row to accept.accepted]
        if (target != null) {
            val spec = tween<Float>(110, easing = FastOutSlowInEasing)
            val x by animateFloatAsState(target.left - origin.x, spec, label = "ringX")
            val y by animateFloatAsState(target.top - origin.y, spec, label = "ringY")
            val w by animateFloatAsState(target.width, spec, label = "ringW")
            val h by animateFloatAsState(target.height, spec, label = "ringH")
            Box(
                Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) - IntOffset(6.dp.roundToPx(), 4.dp.roundToPx()) }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .border(1.5.dp, accent, BlockShape),
            )
        }
    }
}

private val BlockShape = RoundedCornerShape(7.dp)
private val TakenText = Color(0xFF061018)

/** One ending: a start dot (aim here to take nothing) and its words, as many as fit the width. */
@Composable
private fun AimRow(
    slot: Int,
    accept: AcceptDrag,
    accent: Color,
    modifier: Modifier,
    onBlock: (Pair<Int, Int>, Rect) -> Unit,
) {
    val words = accept.rows.getOrNull(slot)
    val current = slot == accept.row
    val bar by animateColorAsState(if (current) Color.White.copy(alpha = 0.05f) else Color.Transparent, tween(90), label = "bar")
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(bar), contentAlignment = Alignment.CenterStart) {
        if (words == null) {
            if (accept.loading && slot == accept.rows.size) {
                Text("✦  more coming…", color = accent.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
            }
            return@Box
        }
        val taken = accept.words.take(accept.accepted)
        FitRow {
            for (i in 0..words.size) {
                val label = if (i == 0) "·" else words[i - 1]
                val color = when {
                    i == 0 -> GlassColors.TextSubtle
                    current && i <= accept.accepted -> TakenText
                    current -> GlassColors.TextPrimary.copy(alpha = 0.88f)
                    i <= accept.accepted && words.take(i) == taken.take(i) -> accent.copy(alpha = 0.6f)
                    else -> GlassColors.TextMuted.copy(alpha = 0.8f)
                }
                val fill = if (current && i in 1..accept.accepted) accent else Color.Transparent
                val text by animateColorAsState(color, tween(90), label = "blockText")
                val bg by animateColorAsState(fill, tween(90), label = "blockFill")
                Text(
                    text = label,
                    color = text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .onGloballyPositioned { onBlock(slot to i, it.boundsInRoot()) }
                        .clip(BlockShape)
                        .background(bg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** Lays children out left to right with a small gap and leaves out whatever would not fit whole. */
@Composable
private fun FitRow(content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val gap = 3.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose.copy(maxWidth = Constraints.Infinity)) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, height) {
            var x = 0
            for (p in placeables) {
                if (x + p.width > constraints.maxWidth) break
                p.placeRelative(x, (height - p.height) / 2)
                x += p.width + gap
            }
        }
    }
}

/**
 * Swipe up on the spacebar over a word or selection: its variants as fixed rows over the keys,
 * first one at the bottom by the thumb, like the prediction aim. Rows never move or resize; one
 * ring glides to the row the finger is at. AI answers fill empty rows above as they land, and the
 * row still waiting shows the same sweep as the spacebar.
 */
@Composable
internal fun LadderPanel(ladder: LadderState, modifier: Modifier = Modifier) {
    val accent = LocalGlassTint.current.color
    val tops = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    Box(modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
        Column(Modifier.fillMaxSize()) {
            for (slot in MAX_RUNGS - 1 downTo 0) {
                val rung = ladder.rungs.getOrNull(slot)
                val n = slot + 1
                val color = when {
                    rung == null -> Color.Transparent
                    n == ladder.step -> GlassColors.TextPrimary
                    ladder.kind == LadderKind.FIX && n < ladder.step -> accent.copy(alpha = 0.75f)
                    rung.ai || rung.review -> accent.copy(alpha = 0.7f)
                    else -> GlassColors.TextPrimary.copy(alpha = 0.7f)
                }
                val text by animateColorAsState(color, tween(90), label = "rungText")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned { tops[slot] = it.positionInParent().y to it.size.height.toFloat() },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    when {
                        rung == null -> Unit
                        rung.pending -> LoadingSweep(Modifier.fillMaxWidth())
                        else -> Text(
                            text = rung.label,
                            color = text,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
        val target = tops[ladder.step - 1]
        val spec = tween<Float>(110, easing = FastOutSlowInEasing)
        val y by animateFloatAsState(target?.first ?: 0f, spec, label = "rungY")
        val h by animateFloatAsState(target?.second ?: 0f, spec, label = "rungH")
        val shown by animateFloatAsState(if (target != null) 1f else 0f, tween(90), label = "rungRing")
        if (shown > 0f) {
            val density = LocalDensity.current
            Box(
                Modifier
                    .offset { IntOffset(0, y.roundToInt()) }
                    .fillMaxWidth()
                    .height(with(density) { h.toDp() })
                    .alpha(shown)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.5.dp, accent, RoundedCornerShape(8.dp)),
            )
        }
    }
}

/** A fragment is selected: its AI rephrasings as full cards, plus delete / AI / back to keys. */
@Composable
internal fun PhrasePanel(
    phrase: PhraseLens,
    onPick: (String) -> Unit,
    onDelete: () -> Unit,
    onAi: () -> Unit,
    onKeys: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalGlassTint.current.color
    Column(
        modifier = modifier
            .fillMaxSize()
            // Keys sit hidden underneath: touches here must not reach them.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = "“" + phrase.text.trim() + "”",
            color = GlassColors.TextSubtle,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            phrase.ai.forEach { variant ->
                Text(
                    text = variant,
                    color = GlassColors.TextPrimary.copy(alpha = 0.92f),
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(GlassShapes.Key)
                        .background(PanelFill)
                        .clickable { onPick(variant) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
            when {
                phrase.aiLoading -> Text("✦  rephrasing…", color = accent.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(12.dp))
                phrase.ai.isEmpty() -> Text("No rephrasings. Try ✦ AI.", color = GlassColors.TextSubtle, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PanelAction(PhosphorIcons.Regular.SelectionAll, "All", Modifier.weight(1f), onClick = onSelectAll)
            PanelAction(PhosphorIcons.Regular.Backspace, "Delete", Modifier.weight(1f), onClick = onDelete)
            PanelAction(PhosphorIcons.Regular.Sparkle, "AI", Modifier.weight(1f), accent = true, onClick = onAi)
            PanelAction(PhosphorIcons.Regular.Keyboard, "Keys", Modifier.weight(1f), onClick = onKeys)
        }
    }
}

@Composable
private fun PanelAction(icon: ImageVector, label: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val tint = LocalGlassTint.current.color
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(GlassShapes.Pill)
            .background(if (accent) tint.copy(alpha = 0.16f) else PanelFill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (accent) tint else GlassColors.TextPrimary.copy(alpha = 0.86f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = color,
                fontSize = 14.sp,
                fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
