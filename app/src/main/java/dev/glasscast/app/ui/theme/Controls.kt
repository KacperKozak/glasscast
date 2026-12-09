package dev.glasscast.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Borderless icon button that only shows a quiet fill while pressed. */
@Composable
fun GhostIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 18.dp,
    tint: Color = GlassColors.TextMuted,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(if (pressed) 0.08f else 0f, Motion.Snappy, label = "ghostPress")
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .quietFill(CircleShape, pressAlpha)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription,
            tint = if (enabled) tint else GlassColors.TextSubtle,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Row of plain text segments; the selected one sits on a [tintWash] pill. */
@Composable
fun SegmentedTextRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    wrap: Boolean = false,
) {
    val tint = LocalGlassTint.current.color
    val segments: @Composable () -> Unit = {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val fg by animateColorAsState(
                if (selected) tint else GlassColors.TextMuted,
                label = "segmentFg",
            )
            Box(
                modifier = Modifier
                    .then(if (selected) Modifier.tintWash(GlassShapes.Pill, 0.9f) else Modifier.clip(GlassShapes.Pill))
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                    .heightIn(min = if (compact) 28.dp else 34.dp)
                    .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = fg,
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
    if (wrap) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { segments() }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { segments() }
    }
}

/**
 * Minimal text field: no box, just a hairline bottom rule that turns tint on focus
 * and Rose on error.
 */
@Composable
fun UnderlineField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    textStyle: TextStyle = TextStyle(color = GlassColors.TextPrimary, fontSize = 15.sp),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val tint = LocalGlassTint.current.color
    val focused by interactionSource.collectIsFocusedAsState()
    val ruleColor by animateColorAsState(
        when {
            isError -> GlassColors.Rose
            focused -> tint
            else -> Color.White.copy(alpha = 0.14f)
        },
        label = "underlineRule",
    )
    val labelColor by animateColorAsState(
        when {
            isError -> GlassColors.Rose
            focused -> tint
            else -> GlassColors.TextSubtle
        },
        label = "underlineLabel",
    )
    Column(modifier) {
        if (label != null) {
            GlassSectionLabel(label, color = labelColor)
            Spacer(Modifier.height(6.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle,
            cursorBrush = SolidColor(if (isError) GlassColors.Rose else tint),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val stroke = if (focused || isError) 1.dp.toPx() else 1f
                    val y = size.height - stroke / 2f
                    drawLine(ruleColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
                },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = textStyle.copy(color = GlassColors.TextSubtle))
                    }
                    inner()
                }
            },
        )
    }
}

/** Plain list row for settings: optional leading glyph, title / subtitle and trailing slot. */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(GlassShapes.Tile)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) {
            Icon(leading, null, tint = GlassColors.TextMuted, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = GlassColors.TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, color = GlassColors.TextSubtle, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

/** Row of tint swatches with a single outer ring that glides to the selected one. */
@Composable
fun TintSwatches(
    selected: GlassTint,
    onSelect: (GlassTint) -> Unit,
    modifier: Modifier = Modifier,
    tints: List<GlassTint> = TintPalette.all,
    swatchSize: Dp = 26.dp,
    spacing: Dp = 10.dp,
) {
    val ringGap = 5.dp
    val slot = swatchSize + ringGap * 2
    val selectedIndex = tints.indexOfFirst { it.id == selected.id }.coerceAtLeast(0)
    val ringOffset by animateDpAsState(
        targetValue = (slot + spacing) * selectedIndex,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 600f),
        label = "tintRing",
    )
    val ringColor by animateColorAsState(selected.color, label = "tintRingColor")
    Box(modifier) {
        Box(
            Modifier
                .offset(x = ringOffset)
                .size(slot)
                .border(1.dp, ringColor.copy(alpha = 0.85f), CircleShape),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
            tints.forEach { tint ->
                Box(
                    Modifier
                        .size(slot)
                        .clip(CircleShape)
                        .selectable(
                            selected = tint.id == selected.id,
                            role = Role.RadioButton,
                            onClick = { onSelect(tint) },
                        )
                        .semantics { contentDescription = tint.name },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(swatchSize)
                            .clip(CircleShape)
                            .drawBehind { drawCircle(tint.color.copy(alpha = 0.92f)) }
                            .hairline(CircleShape, 0.18f),
                    )
                }
            }
        }
    }
}

