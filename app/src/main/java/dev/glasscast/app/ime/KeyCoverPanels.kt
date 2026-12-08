package dev.glasscast.app.ime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
 * Drag right on the spacebar is taking predicted words. Top: what is in the field so far, with
 * a caret where the next word lands. Below, a fixed three-slot reel: the option ↑ leads to,
 * the current one (its next word fills up as the finger moves right), and the one ↓ goes back to.
 * Nothing changes height, so the text never jumps while the thumb moves.
 */
@Composable
internal fun AcceptPanel(accept: AcceptDrag, modifier: Modifier = Modifier) {
    val accent = LocalGlassTint.current.color
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp)) {
        CommittedLine(accept, accent)
        Spacer(Modifier.weight(1f))
        val up = accept.upcoming.firstOrNull()
        PeekRow(
            text = when {
                up != null -> up.joinToString(" ")
                accept.loading -> "✦ more coming…"
                else -> null
            },
            arrow = "↑",
            dim = up == null,
        )
        Spacer(Modifier.height(4.dp))
        val slot = ReelSlot(accept.index, accept.optionsAt, accept.rest)
        AnimatedContent(
            targetState = slot,
            contentKey = { it.index to it.at },
            transitionSpec = {
                if (targetState.at != initialState.at) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val up = targetState.index > initialState.index
                    (slideInVertically(tween(140)) { if (up) -it else it } + fadeIn(tween(140))) togetherWith
                        (slideOutVertically(tween(140)) { if (up) it else -it } + fadeOut(tween(100)))
                }
            },
            label = "reel",
        ) { s ->
            CurrentCard(s.rest, accept.progress, "${accept.index + 1}/${accept.options.size.coerceAtLeast(1)}", accent)
        }
        Spacer(Modifier.height(4.dp))
        PeekRow(text = accept.previous?.joinToString(" "), arrow = "↓", dim = true)
    }
}

private data class ReelSlot(val index: Int, val at: Int, val rest: List<String>)

/** Context (grey) + words taken so far (accent) + caret. Long text keeps its end visible. */
@Composable
private fun CommittedLine(accept: AcceptDrag, accent: androidx.compose.ui.graphics.Color) {
    val ctx = contextTail(accept.context).orEmpty()
    val taken = accept.words.take(accept.accepted).joinToString(" ").ifEmpty { accept.partial }
    val full = ctx + taken
    val cut = (full.length - MAX_COMMITTED).coerceAtLeast(0)
    val shown = if (cut > 0) "…" + full.substring(cut) else full
    val ctxEnd = if (cut > 0) (ctx.length - cut).coerceAtLeast(0) + 1 else ctx.length
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = GlassColors.TextSubtle)) { append(shown.take(ctxEnd)) }
                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(shown.drop(ctxEnd)) }
            },
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(Modifier.padding(start = 2.dp).width(2.dp).height(18.dp).background(accent))
    }
}

/** The option being taken: next word in a pill that fills as the finger moves right, then the rest. */
@Composable
private fun CurrentCard(rest: List<String>, progress: Float, counter: String, accent: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(GlassShapes.Key)
            .background(PanelFill)
            .border(1.dp, accent.copy(alpha = 0.45f), GlassShapes.Key)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rest.isEmpty()) {
            Text("end of the prediction", color = GlassColors.TextSubtle, fontSize = 15.sp, modifier = Modifier.weight(1f))
        } else {
            Text(
                text = rest.first(),
                color = GlassColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .clip(GlassShapes.Pill)
                    .drawBehind {
                        drawRect(accent.copy(alpha = 0.10f))
                        drawRect(accent.copy(alpha = 0.32f), size = size.copy(width = size.width * progress.coerceIn(0f, 1f)))
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
            Text(
                text = rest.drop(1).joinToString(" "),
                color = GlassColors.TextMuted,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        }
        Text(counter, color = GlassColors.TextSubtle, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** One dim line for the option above / below the current one (empty slot keeps its height). */
@Composable
private fun PeekRow(text: String?, arrow: String, dim: Boolean) {
    Row(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (text != null) {
            Text(
                "$arrow  $text",
                color = GlassColors.TextSubtle.copy(alpha = if (dim) 0.55f else 0.95f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val MAX_COMMITTED = 46

/** The last few words before the insertion point, as context ("…bo dzisiaj "). */
private fun contextTail(context: String): String? {
    if (context.isBlank()) return null
    val words = context.trimEnd().split(Regex("\\s+"))
    val tail = words.takeLast(4).joinToString(" ")
    val sep = if (context.last().isWhitespace()) " " else ""
    return (if (words.size > 4) "…" else "") + tail + sep
}

/** A fragment is selected: its AI rephrasings as full cards, plus delete / AI / back to keys. */
@Composable
internal fun PhrasePanel(
    phrase: PhraseLens,
    onPick: (String) -> Unit,
    onDelete: () -> Unit,
    onAi: () -> Unit,
    onKeys: () -> Unit,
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
            PanelAction("⌫  Delete", Modifier.weight(1f), onClick = onDelete)
            PanelAction("✦  AI", Modifier.weight(1f), accent = true, onClick = onAi)
            PanelAction("⌨  Keys", Modifier.weight(1f), onClick = onKeys)
        }
    }
}

@Composable
private fun PanelAction(label: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val tint = LocalGlassTint.current.color
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(GlassShapes.Pill)
            .background(if (accent) tint.copy(alpha = 0.16f) else PanelFill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (accent) tint else GlassColors.TextPrimary.copy(alpha = 0.86f),
            fontSize = 14.sp,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
    }
}
