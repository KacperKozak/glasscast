package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint

/**
 * The keyboard's own one-line fields (Calc, snippet / AI action editing, AI re-prompt) get the same
 * spacebar cursor and word selection as a real text field. [anchor] stays put, [focus] moves, so the
 * selection remembers which end is growing.
 */
internal data class FieldSel(val anchor: Int, val focus: Int) {
    val start: Int get() = minOf(anchor, focus)
    val end: Int get() = maxOf(anchor, focus)
    val collapsed: Boolean get() = anchor == focus

    companion object {
        fun at(i: Int) = FieldSel(i, i)
    }
}

internal data class FieldEdit(val text: String, val sel: FieldSel)

internal object FieldOps {
    fun clamp(text: String, sel: FieldSel) = FieldSel(sel.anchor.coerceIn(0, text.length), sel.focus.coerceIn(0, text.length))

    fun type(text: String, sel: FieldSel, input: String): FieldEdit {
        val s = clamp(text, sel)
        return FieldEdit(text.substring(0, s.start) + input + text.substring(s.end), FieldSel.at(s.start + input.length))
    }

    fun backspace(text: String, sel: FieldSel): FieldEdit {
        val s = clamp(text, sel)
        return when {
            !s.collapsed -> FieldEdit(text.removeRange(s.start, s.end), FieldSel.at(s.start))
            s.focus == 0 -> FieldEdit(text, s)
            else -> {
                // Don't split a surrogate pair (emoji).
                val from = if (s.focus >= 2 && text[s.focus - 1].isLowSurrogate() && text[s.focus - 2].isHighSurrogate()) s.focus - 2 else s.focus - 1
                FieldEdit(text.removeRange(from, s.focus), FieldSel.at(from))
            }
        }
    }

    fun move(text: String, sel: FieldSel, delta: Int): FieldSel = FieldSel.at((clamp(text, sel).focus + delta).coerceIn(0, text.length))

    /** Word selection from [from] (the moving end) by [steps] words, keeping [anchor]. */
    fun select(text: String, anchor: Int, from: Int, steps: Int): FieldSel =
        FieldSel(anchor.coerceIn(0, text.length), WordBoundaryHelper.stepWords(text, from, steps))
}

/**
 * The text of an internal field with its caret (or selection) where it really is; scrolls to keep
 * the caret in view. Shows [placeholder] while empty.
 */
@Composable
internal fun FieldText(
    text: String,
    sel: FieldSel,
    placeholder: String,
    modifier: Modifier = Modifier,
    color: Color = GlassColors.TextPrimary,
    fontSize: Int = 14,
    mono: Boolean = false,
) {
    val accent = LocalGlassTint.current.color
    if (text.isEmpty()) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            BlinkingCaret()
            Text(placeholder, color = GlassColors.TextSubtle, fontSize = fontSize.sp, maxLines = 1, modifier = Modifier.padding(start = 2.dp))
        }
        return
    }
    val s = FieldOps.clamp(text, sel)
    val scroll = rememberScrollState()
    val caret = remember { BringIntoViewRequester() }
    LaunchedEffect(text, s) { caret.bringIntoView() }
    val family = if (mono) FontFamily.Monospace else FontFamily.Default
    @Composable
    fun Part(t: String, m: Modifier = Modifier, c: Color = color) {
        if (t.isNotEmpty()) Text(t, color = c, fontSize = fontSize.sp, fontFamily = family, maxLines = 1, softWrap = false, modifier = m)
    }
    Row(modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        Part(text.substring(0, s.start))
        if (s.collapsed) {
            Row(Modifier.bringIntoViewRequester(caret)) { BlinkingCaret() }
        } else {
            Part(
                text.substring(s.start, s.end),
                Modifier.bringIntoViewRequester(caret).background(accent.copy(alpha = 0.28f)),
            )
        }
        Part(text.substring(s.end))
    }
}
