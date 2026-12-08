package dev.glasscast.app.ime

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Key sizes, scaled to the screen like Gboard (rows ≈ 6.5% of screen height). */
internal data class KeyMetrics(val keyHeight: Dp, val rowGap: Dp) {
    val areaHeight: Dp get() = keyHeight * 4 + rowGap * 3

    companion object {
        fun forScreen(screenHeightDp: Int): KeyMetrics {
            val pitch = (screenHeightDp * 0.064f).coerceIn(54f, 78f)
            val gap = 8f
            return KeyMetrics((pitch - gap).dp, gap.dp)
        }
    }
}

internal val LocalKeyMetrics = staticCompositionLocalOf { KeyMetrics(46.dp, 8.dp) }

internal val KeyHeight: Dp
    @Composable @ReadOnlyComposable get() = LocalKeyMetrics.current.keyHeight
internal val KeyRowGap: Dp
    @Composable @ReadOnlyComposable get() = LocalKeyMetrics.current.rowGap
/** Fixed height of the key area; panels fill exactly this so the keyboard never resizes. */
internal val KeyAreaHeight: Dp
    @Composable @ReadOnlyComposable get() = LocalKeyMetrics.current.areaHeight

/**
 * Key-down vibration. The view haptic constants are barely felt on Pixels, so keys use a crisp
 * click primitive (like Gboard) and fall back to the predefined click / the view haptic.
 */
internal class KeyFeedback(context: Context, private val view: View) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val click: VibrationEffect? = vibrator?.let { v ->
        when {
            !v.hasVibrator() -> null
            Build.VERSION.SDK_INT >= 30 && v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) ->
                VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f).compose()
            else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        }
    }

    private val tick: VibrationEffect? = vibrator?.let { v ->
        when {
            !v.hasVibrator() -> null
            Build.VERSION.SDK_INT >= 30 && v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) ->
                VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f).compose()
            else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
    }

    /** Finger down on a key. */
    fun key() = play(click, HapticFeedbackConstants.KEYBOARD_TAP)

    /** Light step: cursor / selection / ladder rungs. */
    fun step() = play(tick, HapticFeedbackConstants.CLOCK_TICK)

    private fun play(effect: VibrationEffect?, fallback: Int) {
        val v = vibrator
        if (effect != null && v != null) {
            // USAGE_TOUCH: the system "touch feedback" switch still turns it off.
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
                else v.vibrate(effect)
            }.isSuccess
            if (ok) return
        }
        view.performHapticFeedback(fallback)
    }
}

internal val LocalKeyFeedback = staticCompositionLocalOf<KeyFeedback?> { null }
