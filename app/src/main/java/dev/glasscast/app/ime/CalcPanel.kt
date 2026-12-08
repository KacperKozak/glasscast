package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import dev.glasscast.app.core.CalcEngine
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint

/** Currencies offered as one-tap chips, most used first; any other ISO code can be typed. */
internal val CALC_CURRENCIES = listOf("PLN", "EUR", "USD", "GBP", "CHF", "JPY", "CZK", "SEK", "NOK", "DKK", "CAD", "AUD", "HUF", "CNY")

/**
 * Calc takes over the tab row: the expression (with a real caret) and its live result on the right.
 * Enter or a tap on the result writes the result into the text field.
 */
@Composable
internal fun CalcBar(
    input: String,
    sel: FieldSel,
    result: CalcEngine.Result?,
    onInsert: () -> Unit,
    onClose: () -> Unit,
) {
    val accent = LocalGlassTint.current.color
    Row(
        modifier = Modifier.fillMaxWidth().height(ToolbarHeight).padding(horizontal = 2.dp),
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FieldText(input, sel, "100 * 23 USD in PLN", Modifier.weight(1f), fontSize = 15, mono = true)
            when (result) {
                is CalcEngine.Result.Value -> Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(GlassShapes.Pill)
                        .background(accent.copy(alpha = 0.14f))
                        .clickable(onClick = onInsert)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "= ${result.text}",
                        color = accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 170.dp),
                    )
                }
                CalcEngine.Result.NeedsRates -> Box(Modifier.widthIn(min = 60.dp).padding(end = 8.dp)) {
                    Text("rates…", color = GlassColors.TextSubtle, fontSize = 12.sp)
                    LoadingSweep(Modifier.align(Alignment.BottomCenter))
                }
                null -> Unit
            }
        }
        BarCloseButton(onClose, "Close Calc")
    }
}

/**
 * Calculator keys in the key area: currencies on top, maths on the left, digits on the right,
 * the spacebar (same cursor / selection drags as anywhere) and Enter at the bottom.
 */
@Composable
internal fun CalcPad(
    modifier: Modifier,
    onKey: (String) -> Unit,
    onClear: () -> Unit,
    onEquals: () -> Unit,
    onEnter: () -> Unit,
    onLetters: () -> Unit,
    backspace: @Composable (Modifier) -> Unit,
    spacebar: @Composable (Modifier) -> Unit,
) {
    val accent = LocalGlassTint.current.color

    @Composable
    fun RowScope.Sym(label: String, weight: Float = 1f, insert: String = label) = SimpleKeyCap(
        label,
        Modifier.weight(weight).fillMaxHeight(),
        bgColor = KeyIdle,
        textColor = GlassColors.TextPrimary.copy(alpha = 0.8f),
        fontSize = 20,
        onClick = { onKey(insert) },
    )

    @Composable
    fun RowScope.Digit(label: String, weight: Float = 1f) =
        SimpleKeyCap(label, Modifier.weight(weight).fillMaxHeight(), fontSize = 22, onClick = { onKey(label) })

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KeyRowGap)) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().weight(0.72f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                CurrencyChip("in", accent.copy(alpha = 0.14f), accent) { onKey(" in ") }
            }
            items(CALC_CURRENCIES) { code ->
                CurrencyChip(code, PanelFill, GlassColors.TextPrimary) { onKey(" $code ") }
            }
        }
        KeyRow(Modifier.weight(1f)) {
            Sym("("); Sym(")"); Sym("^"); Sym("÷")
            Digit("7"); Digit("8"); Digit("9")
            backspace(Modifier.weight(1f).fillMaxHeight())
        }
        KeyRow(Modifier.weight(1f)) {
            Sym("√"); Sym("π"); Sym("%"); Sym("×")
            Digit("4"); Digit("5"); Digit("6")
            SimpleKeyCap("AC", Modifier.weight(1f).fillMaxHeight(), bgColor = KeyIdle, textColor = GlassColors.Rose, fontSize = 15, onClick = onClear)
        }
        KeyRow(Modifier.weight(1f)) {
            SimpleKeyCap("ABC", Modifier.weight(2f).fillMaxHeight(), bgColor = KeyIdle, textColor = GlassColors.TextMuted, fontSize = 13, onClick = onLetters)
            Sym("−"); Sym("+")
            Digit("1"); Digit("2"); Digit("3")
            SimpleKeyCap("=", Modifier.weight(1f).fillMaxHeight(), bgColor = KeyIdle, textColor = accent, fontSize = 22, onClick = onEquals)
        }
        KeyRow(Modifier.weight(1f)) {
            spacebar(Modifier.weight(4f).fillMaxHeight())
            Digit("0", 2f)
            Sym(".")
            EnterKey(Modifier.weight(1f).fillMaxHeight(), onClick = onEnter)
        }
    }
}

@Composable
private fun CurrencyChip(label: String, fill: Color, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clip(GlassShapes.Pill)
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
