package dev.glasscast.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Soft, airy dark-glass palette shared by the launcher and the keyboard. */
object GlassColors {
    // Base tones
    val GlassBase = Color(0xFF090C14)
    val Scrim = Color(0x590A0D16)
    val Panel = Color(0x8C111522)
    val Card = Color(0x14FFFFFF)
    val CardElevated = Color(0x24FFFFFF)

    // Specular sheen (top-edge light catching the glass rim)
    val SheenTop = Color(0x22FFFFFF)
    val SheenBottom = Color(0x05FFFFFF)
    val Gloss = Color(0x0AFFFFFF)
    val Border = Color(0x12FFFFFF)

    // Accents are user-configurable: read `LocalGlassTint.current.color`.
    /** Error / destructive colour. Intentionally not tint-driven. */
    val Rose = Color(0xFFFF9EB1)

    // Text
    val TextPrimary = Color.White
    val TextMuted = Color.White.copy(alpha = 0.82f)
    val TextSubtle = Color.White.copy(alpha = 0.72f)

    // Keyboard
    val KeyboardBgTop = Color(0xE6121724)
    val KeyboardBg = Color(0xF20A0D15)
    val KeyBg = Color(0x1AFFFFFF)
    val KeyActionBg = Color(0x0DFFFFFF)
    val KeyPressed = Color(0x33FFFFFF)
}

private fun glassColorScheme(accent: Color) = darkColorScheme(
    primary = accent,
    secondary = accent,
    error = GlassColors.Rose,
    background = Color.Transparent,
    surface = GlassColors.Panel,
    onPrimary = Color(0xFF061018),
    onSecondary = Color(0xFF061018),
    onBackground = GlassColors.TextPrimary,
    onSurface = GlassColors.TextPrimary,
    onSurfaceVariant = GlassColors.TextMuted,
    outline = GlassColors.Border,
)

private val GlassTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Normal, fontSize = 24.sp, letterSpacing = 0.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
        labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.6.sp),
    )
}

/** Large, airy editorial headline (clock, sheet titles). */
val DisplayEditorial = TextStyle(
    fontWeight = FontWeight.ExtraLight,
    fontSize = 34.sp,
    letterSpacing = (-0.5).sp,
)

/** Editorial display style, exposed alongside the Material typography. */
@Suppress("UnusedReceiverParameter")
val Typography.displayEditorial: TextStyle get() = DisplayEditorial

@Composable
fun GlassCastTheme(
    tint: GlassTint = TintPalette.Glacier,
    content: @Composable () -> Unit,
) {
    val animated by animateColorAsState(
        targetValue = tint.color,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "glassTint",
    )
    val animatedTint = tint.copy(color = animated)
    val colorScheme = remember(animated) { glassColorScheme(animated) }
    CompositionLocalProvider(LocalGlassTint provides animatedTint) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GlassTypography,
            content = content,
        )
    }
}
