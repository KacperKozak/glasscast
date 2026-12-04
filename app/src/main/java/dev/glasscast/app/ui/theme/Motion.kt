package dev.glasscast.app.ui.theme

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** Shared motion tokens so every surface settles with the same physics. */
object Motion {
    val Settle = spring<Float>(dampingRatio = 0.86f, stiffness = 380f)
    val SettleDp = spring<Dp>(dampingRatio = 0.86f, stiffness = 380f)
    val SettleSize = spring<IntSize>(dampingRatio = 0.86f, stiffness = 380f)
    val SettleOffset = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 380f)
    val SettlePoint = spring<Offset>(dampingRatio = 0.86f, stiffness = 380f)
    val SettleRect = spring<Rect>(dampingRatio = 0.86f, stiffness = 380f)
    val Snappy = spring<Float>(dampingRatio = 0.78f, stiffness = 700f)
    val Lift = spring<Float>(dampingRatio = 0.60f, stiffness = 900f)
    val Reorder = spring<IntOffset>(dampingRatio = 0.82f, stiffness = 600f)
    val Blur = spring<Float>(dampingRatio = 1.00f, stiffness = 300f)
    val FadeOut = tween<Float>(160, easing = FastOutLinearInEasing)
    val FadeIn = tween<Float>(240, delayMillis = 60, easing = LinearOutSlowInEasing)
}
