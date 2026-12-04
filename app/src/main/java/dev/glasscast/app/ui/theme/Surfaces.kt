package dev.glasscast.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Tilt of the tint wash gradient, measured from vertical. */
private const val WashAngleDegrees = 18.0
private val WashDirX = sin(Math.toRadians(WashAngleDegrees)).toFloat()
private val WashDirY = cos(Math.toRadians(WashAngleDegrees)).toFloat()

/** Single-pixel white outline with no fill: the idle state of every quiet control. */
fun Modifier.hairline(shape: Shape, alpha: Float = 0.10f): Modifier =
    border(Dp.Hairline, Color.White.copy(alpha = alpha), shape)

/**
 * Selected / active surface: an 18° tilted wash of the current [LocalGlassTint] with a gradient rim
 * that is brightest on the leading edge. Pass [color] to override the tint (e.g. destructive Rose).
 */
fun Modifier.tintWash(
    shape: Shape,
    strength: Float = 1f,
    color: Color = Color.Unspecified,
): Modifier = composed {
    val tint = if (color.isSpecified) color else LocalGlassTint.current.color
    Modifier
        .clip(shape)
        .drawWithCache {
            // Project the bounds onto the tilted axis so the gradient spans the whole shape.
            val center = Offset(size.width / 2f, size.height / 2f)
            val half = (abs(size.width * WashDirX) + abs(size.height * WashDirY)) / 2f
            val start = Offset(center.x - WashDirX * half, center.y - WashDirY * half)
            val end = Offset(center.x + WashDirX * half, center.y + WashDirY * half)
            val fill = Brush.linearGradient(
                listOf(tint.copy(alpha = 0.16f * strength), tint.copy(alpha = 0.04f * strength)),
                start = start,
                end = end,
            )
            val rim = Brush.linearGradient(
                listOf(
                    lerp(tint, Color.White, 0.45f).copy(alpha = 0.38f * strength),
                    Color.White.copy(alpha = 0.07f * strength),
                ),
                start = start,
                end = end,
            )
            val strokePx = 1.dp.toPx()
            val outline = shape.createOutline(size, layoutDirection, this)
            val rimOutline = shape.createOutline(
                Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
                layoutDirection,
                this,
            )
            val stroke = Stroke(strokePx)
            onDrawBehind {
                drawOutline(outline, fill)
                translate(strokePx / 2f, strokePx / 2f) {
                    drawOutline(rimOutline, rim, style = stroke)
                }
            }
        }
}

/** Barely-there white fill for hover / pressed states. */
fun Modifier.quietFill(shape: Shape, alpha: Float = 0.04f): Modifier =
    background(Color.White.copy(alpha = alpha), shape)

/** One-pixel horizontal rule. */
@Composable
fun HairlineDivider(modifier: Modifier = Modifier, inset: Dp = 0.dp, alpha: Float = 0.07f) {
    Spacer(
        modifier
            .fillMaxWidth()
            .padding(horizontal = inset)
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color = Color.White.copy(alpha = alpha),
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 1f,
                )
            },
    )
}
