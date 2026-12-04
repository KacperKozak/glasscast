package dev.glasscast.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Corner language for every glass surface in the app. */
object GlassShapes {
    val Pill: Shape = CircleShape
    val Sheet: Shape = RoundedCornerShape(30.dp)
    val Card: Shape = RoundedCornerShape(20.dp)
    val Tile: Shape = RoundedCornerShape(14.dp)
    val Key: Shape = RoundedCornerShape(12.dp)
    val Token: Shape = RoundedCornerShape(7.dp)
}

/** Faint white-to-transparent rim: light catching the top edge of the glass. */
val SpecularRim: Brush = Brush.verticalGradient(listOf(GlassColors.SheenTop, GlassColors.SheenBottom))

private val KeyRim: Brush = Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color.Transparent))
private val GlossFill: Brush = Brush.verticalGradient(0f to GlassColors.Gloss, 0.6f to Color.Transparent)

fun Modifier.specularRim(shape: Shape, width: Dp = 1.dp): Modifier = border(width, SpecularRim, shape)

/**
 * Untinted frosted glass: translucent fill, soft top gloss and a specular rim.
 * Use for pills, cards and chips that sit on already-blurred content.
 */
fun Modifier.glassSurface(
    shape: Shape,
    fill: Color = GlassColors.Card,
    rim: Boolean = true,
): Modifier = clip(shape)
    .background(fill)
    .background(GlossFill)
    .then(if (rim) Modifier.specularRim(shape) else Modifier)

/** Accent-tinted glass with a luminous gradient fill and a matching tinted rim. */
fun Modifier.tintedGlass(shape: Shape, accent: Color, strength: Float = 1f): Modifier = clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.24f * strength), accent.copy(alpha = 0.10f * strength)),
        ),
    )
    .border(
        1.dp,
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.42f * strength), accent.copy(alpha = 0.06f))),
        shape,
    )

/** Borderless floating keycap face with a whisper of top sheen. */
fun Modifier.keyFace(fill: Color, shape: Shape = GlassShapes.Key): Modifier = clip(shape)
    .background(fill)
    .background(GlossFill)
    .border(0.5.dp, KeyRim, shape)

/** Small uppercase tracked label for section headers. */
@Composable
fun GlassSectionLabel(text: String, modifier: Modifier = Modifier, color: Color = GlassColors.TextSubtle) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier,
    )
}

/**
 * Minimal pill chip. Untinted when idle, accent-tinted glass when [selected].
 */
@Composable
fun GlassChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accent: Color = GlassColors.Accent,
    enabled: Boolean = true,
    leading: ImageVector? = null,
    labelColor: Color? = null,
    role: Role = Role.Button,
    compact: Boolean = false,
) {
    val fg = labelColor ?: when {
        !enabled -> GlassColors.TextSubtle
        selected -> accent
        else -> GlassColors.TextPrimary.copy(alpha = 0.86f)
    }
    Row(
        modifier = modifier
            .then(
                if (selected) Modifier.tintedGlass(GlassShapes.Pill, accent, 0.85f)
                else Modifier.glassSurface(GlassShapes.Pill, GlassColors.Card),
            )
            .clickable(enabled = enabled, role = role, onClick = onClick)
            .heightIn(min = if (compact) 30.dp else 36.dp)
            .padding(horizontal = if (compact) 11.dp else 14.dp, vertical = if (compact) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leading != null) {
            Icon(leading, null, tint = fg, modifier = Modifier.size(if (compact) 13.dp else 15.dp))
        }
        Text(
            text = label,
            color = fg,
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Primary (accent-tinted) or quiet (plain glass) action button. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    accent: Color = GlassColors.Accent,
    leading: ImageVector? = null,
) {
    GlassChip(
        label = text,
        onClick = onClick,
        modifier = modifier,
        selected = primary && enabled,
        accent = accent,
        enabled = enabled,
        leading = leading,
        labelColor = when {
            !enabled -> GlassColors.TextSubtle
            primary -> accent
            else -> GlassColors.TextMuted
        },
    )
}

/** Circular glass icon button (settings gear, close, etc.). */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 18.dp,
    tint: Color = GlassColors.TextMuted,
    rim: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .glassSurface(CircleShape, if (rim) GlassColors.Card else Color.Transparent, rim = rim)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Large frosted pill container (search bars). */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    fill: Color = GlassColors.Panel,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .glassSurface(GlassShapes.Pill, fill)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Soft circular icon badge used as a leading glyph in lists. */
@Composable
fun GlassIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.11f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}
