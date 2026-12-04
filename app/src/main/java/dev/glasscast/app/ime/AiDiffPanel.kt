package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.Check
import com.adamglin.phosphoricons.regular.PaperPlaneRight
import com.adamglin.phosphoricons.regular.PencilSimple
import dev.glasscast.app.core.ai.DiffSegment
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.glassSurface

internal data class AiAction(
    val label: String,
    val systemPrompt: String,
    val icon: ImageVector? = null,
)

internal data class AiDiffSession(
    val target: RewriteTarget,
    val actionLabel: String,
    val basePrompt: String,
    val segments: List<DiffSegment>,
    val repromptMode: Boolean = false,
    val repromptInput: String = "",
)

internal val AI_ACTIONS = listOf(
    AiAction(
        label = "Fix PL/EN",
        systemPrompt = "Fix Polish diacritics, spelling, grammar, and mixed Polish/English phrasing while preserving the original meaning and language mix. Return only the corrected text.",
    ),
    AiAction(
        label = "EN",
        systemPrompt = "Translate the user's text into natural English. Return only the translated text.",
        icon = PhosphorIcons.Regular.ArrowRight,
    ),
    AiAction(
        label = "PL",
        systemPrompt = "Translate the user's text into natural Polish with correct diacritics. Return only the translated text.",
        icon = PhosphorIcons.Regular.ArrowRight,
    ),
    AiAction(
        label = "Shorter",
        systemPrompt = "Rewrite the user's text to be shorter and clearer while keeping the original language and meaning. Return only the rewritten text.",
    ),
)

@Composable
internal fun AiPanelContent(
    loading: Boolean,
    error: String?,
    diffSession: AiDiffSession?,
    onRunAction: (AiAction) -> Unit,
    onToggleHunk: (Int) -> Unit,
    onToggleReprompt: () -> Unit,
    onSendReprompt: () -> Unit,
    onApplyDiff: () -> Unit,
    onCancelDiff: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (diffSession == null) {
            AiActionRow(loading, onRunAction)
        } else {
            AiDiffCard(
                session = diffSession,
                loading = loading,
                onToggleHunk = onToggleHunk,
                onToggleReprompt = onToggleReprompt,
                onSendReprompt = onSendReprompt,
                onApplyDiff = onApplyDiff,
                onCancelDiff = onCancelDiff,
            )
        }

        if (error != null) {
            Text(
                text = error,
                color = GlassColors.Rose.copy(alpha = 0.85f),
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun AiActionRow(loading: Boolean, onRunAction: (AiAction) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AI_ACTIONS.forEach { action ->
            GlassChip(
                label = action.label,
                leading = action.icon,
                onClick = { onRunAction(action) },
                enabled = !loading,
                compact = true,
            )
        }
        if (loading) AiSpinner(16.dp)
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
    onToggleHunk: (Int) -> Unit,
    onToggleReprompt: () -> Unit,
    onSendReprompt: () -> Unit,
    onApplyDiff: () -> Unit,
    onCancelDiff: () -> Unit,
) {
    val changes = session.segments.filterIsInstance<DiffSegment.Change>()
    val acceptedCount = changes.count { it.accepted }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(GlassShapes.Card, GlassColors.Card)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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

        DiffTokens(session.segments, onToggleHunk)

        if (session.repromptMode) {
            RepromptBar(session.repromptInput, loading, onSendReprompt)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassChip(
                label = "Cancel",
                onClick = onCancelDiff,
                compact = true,
                labelColor = GlassColors.TextMuted,
            )
            GlassChip(
                label = "Re-prompt",
                onClick = onToggleReprompt,
                compact = true,
                selected = session.repromptMode,
                accent = LocalGlassTint.current.color,
                leading = PhosphorIcons.Regular.PencilSimple,
            )
            Spacer(Modifier.weight(1f))
            GlassChip(
                label = if (changes.isEmpty()) "Done" else "Apply $acceptedCount/${changes.size}",
                onClick = onApplyDiff,
                enabled = !loading,
                compact = true,
                selected = true,
                leading = PhosphorIcons.Regular.Check,
            )
        }
    }
}

/** Scrollable, clickable word-diff tokens. Accepted hunks glow cyan, rejected ones fade to rose. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiffTokens(segments: List<DiffSegment>, onToggleHunk: (Int) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 92.dp)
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

@Composable
private fun RepromptBar(input: String, loading: Boolean, onSend: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(GlassShapes.Pill, GlassColors.KeyActionBg)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = input.ifEmpty { "Type a tweak (e.g. more casual)…" },
            color = if (input.isEmpty()) GlassColors.TextSubtle else GlassColors.TextPrimary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(GlassShapes.Pill)
                .background(LocalGlassTint.current.color.copy(alpha = 0.14f))
                .clickable(enabled = !loading) { onSend() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PhosphorIcons.Regular.PaperPlaneRight,
                contentDescription = "Send re-prompt",
                tint = LocalGlassTint.current.color,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
