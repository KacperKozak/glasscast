package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Check
import com.adamglin.phosphoricons.regular.PaperPlaneRight
import com.adamglin.phosphoricons.regular.PencilSimple
import androidx.compose.foundation.lazy.grid.items
import dev.glasscast.app.core.ai.AiAction
import dev.glasscast.app.core.ai.DiffSegment
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassShapes

internal data class AiDiffSession(
    val target: RewriteTarget,
    val actionLabel: String,
    val basePrompt: String,
    val segments: List<DiffSegment>,
    val repromptMode: Boolean = false,
    val repromptInput: String = "",
)

/** AI panel sized to the key area: big action tiles, or the diff review once a result is in. */
@Composable
internal fun AiPanelContent(
    loading: Boolean,
    error: String?,
    diffSession: AiDiffSession?,
    actions: List<AiAction>,
    modifier: Modifier,
    onRunAction: (AiAction) -> Unit,
    onEditAction: (AiAction) -> Unit,
    onNewAction: () -> Unit,
    onToggleHunk: (Int) -> Unit,
    onToggleReprompt: () -> Unit,
    onApplyDiff: () -> Unit,
    onCancelDiff: () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (diffSession == null) {
            AiActionGrid(actions, loading, Modifier.weight(1f), onRunAction, onEditAction, onNewAction)
        } else {
            AiDiffCard(
                session = diffSession,
                loading = loading,
                modifier = Modifier.weight(1f),
                onToggleHunk = onToggleHunk,
                onToggleReprompt = onToggleReprompt,
                onApplyDiff = onApplyDiff,
                onCancelDiff = onCancelDiff,
            )
        }

        if (error != null) {
            Text(
                text = error,
                color = GlassColors.Rose.copy(alpha = 0.85f),
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

/** Action tiles (name + prompt preview). Tap runs, hold edits, the last tile adds one. */
@Composable
private fun AiActionGrid(
    actions: List<AiAction>,
    loading: Boolean,
    modifier: Modifier,
    onRunAction: (AiAction) -> Unit,
    onEditAction: (AiAction) -> Unit,
    onNewAction: () -> Unit,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PanelGrid(Modifier.fillMaxSize()) {
            items(actions, key = { it.id }) { action ->
                PanelTile(
                    onClick = { onRunAction(action) },
                    onLongClick = { onEditAction(action) },
                    enabled = !loading,
                ) {
                    Text(
                        text = action.label,
                        color = if (loading) GlassColors.TextSubtle else GlassColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = action.systemPrompt,
                        color = GlassColors.TextSubtle,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item(key = "new") { NewTile("New action", onNewAction) }
        }
        if (loading) AiSpinner(28.dp)
    }
}

@Composable
private fun AiSpinner(size: Dp) {
    CircularProgressIndicator(
        color = LocalGlassTint.current.color,
        trackColor = GlassColors.Card,
        strokeWidth = 2.dp,
        modifier = Modifier.size(size),
    )
}

@Composable
private fun AiDiffCard(
    session: AiDiffSession,
    loading: Boolean,
    modifier: Modifier,
    onToggleHunk: (Int) -> Unit,
    onToggleReprompt: () -> Unit,
    onApplyDiff: () -> Unit,
    onCancelDiff: () -> Unit,
) {
    val changes = session.segments.filterIsInstance<DiffSegment.Change>()
    val acceptedCount = changes.count { it.accepted }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(GlassShapes.Key)
            .background(PanelFill)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = session.actionLabel,
                color = LocalGlassTint.current.color,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "  ·  ${if (session.target.isSelection) "Selection" else "Draft"}  ·  tap a change to toggle",
                color = GlassColors.TextSubtle,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (loading) AiSpinner(14.dp)
        }

        DiffTokens(session.segments, Modifier.weight(1f), onToggleHunk)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassChip(
                label = "Discard",
                onClick = onCancelDiff,
                labelColor = GlassColors.TextMuted,
            )
            GlassChip(
                label = "Re-prompt",
                onClick = onToggleReprompt,
                selected = session.repromptMode,
                accent = LocalGlassTint.current.color,
                leading = PhosphorIcons.Regular.PencilSimple,
            )
            Spacer(Modifier.weight(1f))
            GlassChip(
                label = if (changes.isEmpty()) "Done" else "Apply $acceptedCount/${changes.size}",
                onClick = onApplyDiff,
                enabled = !loading,
                selected = true,
                leading = PhosphorIcons.Regular.Check,
            )
        }
    }
}

/** Scrollable, clickable word-diff tokens. Accepted hunks glow cyan, rejected ones fade to rose. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiffTokens(segments: List<DiffSegment>, modifier: Modifier, onToggleHunk: (Int) -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            segments.forEach { seg ->
                when (seg) {
                    is DiffSegment.Unchanged -> Text(
                        text = seg.text,
                        color = GlassColors.TextPrimary.copy(alpha = 0.82f),
                        fontSize = 14.sp,
                    )
                    is DiffSegment.Change -> {
                        val tint = if (seg.accepted) LocalGlassTint.current.color else GlassColors.Rose
                        val displayText = if (seg.accepted) {
                            seg.replacement.ifEmpty { "∅" }
                        } else {
                            seg.original.ifEmpty { "∅" }
                        }
                        Box(
                            modifier = Modifier
                                .clip(GlassShapes.Token)
                                .background(tint.copy(alpha = if (seg.accepted) 0.16f else 0.12f))
                                .clickable { onToggleHunk(seg.id) }
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = displayText,
                                color = if (seg.accepted) tint else tint.copy(alpha = 0.8f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textDecoration = if (seg.accepted) TextDecoration.None else TextDecoration.LineThrough,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Re-prompt takes over the tab row like Cast: field in the middle, send, ✕ on the right. */
@Composable
internal fun RepromptBar(input: String, loading: Boolean, onSend: () -> Unit, onClose: () -> Unit) {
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
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (input.isEmpty()) BlinkingCaret()
                Text(
                    text = input.ifEmpty { "Type a tweak (e.g. more casual)…" },
                    color = if (input.isEmpty()) GlassColors.TextSubtle else GlassColors.TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    modifier = Modifier.weight(1f, fill = false).padding(start = 2.dp),
                )
                if (input.isNotEmpty()) BlinkingCaret()
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(GlassShapes.Pill)
                    .background(accent.copy(alpha = 0.16f))
                    .clickable(enabled = !loading && input.isNotBlank()) { onSend() },
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    AiSpinner(14.dp)
                } else {
                    Icon(PhosphorIcons.Regular.PaperPlaneRight, "Send re-prompt", tint = accent, modifier = Modifier.size(15.dp))
                }
            }
        }
        BarCloseButton(onClose, "Back to AI result")
    }
}
