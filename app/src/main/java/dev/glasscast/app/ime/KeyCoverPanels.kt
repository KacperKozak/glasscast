package dev.glasscast.app.ime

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
 * Drag right on the spacebar is taking predicted words. Centre: the text so far, the words
 * taken (accent) and the ones a further move right would take. Above: where a move up goes.
 */
@Composable
internal fun AcceptPanel(accept: AcceptDrag, modifier: Modifier = Modifier) {
    val accent = LocalGlassTint.current.color
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        // Nearest next option sits right above the current line, like rungs going up.
        accept.upcoming.take(2).reversed().forEachIndexed { i, words ->
            Text(
                text = "↑  " + words.joinToString(" "),
                color = GlassColors.TextSubtle.copy(alpha = if (i == 0 && accept.upcoming.size > 1) 0.55f else 0.9f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        if (accept.loading) {
            Text("✦  more ways to go on…", color = accent.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(
            text = buildAnnotatedString {
                contextTail(accept.context)?.let { withStyle(SpanStyle(color = GlassColors.TextSubtle)) { append(it) } }
                val taken = accept.words.take(accept.accepted)
                if (taken.isNotEmpty()) {
                    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(taken.joinToString(" ")) }
                    append(" ")
                } else if (accept.partial.isNotEmpty()) {
                    withStyle(SpanStyle(color = GlassColors.TextMuted)) { append(accept.partial) }
                    append("  ")
                }
                val rest = accept.rest
                if (rest.isNotEmpty()) {
                    withStyle(SpanStyle(color = GlassColors.TextPrimary)) { append(rest.first()) }
                    if (rest.size > 1) withStyle(SpanStyle(color = GlassColors.TextMuted)) { append(" " + rest.drop(1).joinToString(" ")) }
                }
            },
            fontSize = 21.sp,
            lineHeight = 28.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val hint = GlassColors.TextSubtle
            Text("←  undo", color = hint, fontSize = 12.sp)
            Text("↑ ↓  other ways", color = hint, fontSize = 12.sp)
            Text("→  next word", color = hint, fontSize = 12.sp)
        }
    }
}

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
