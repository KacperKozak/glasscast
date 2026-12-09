package dev.glasscast.app.ui.shaders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val WaterFrameIntervalMs = 67L
private const val WaterCycleMs = 120_000L
private const val FullTurn = 6.2831855f

/** Runs only for visible Water surfaces. The last phase is held while updates are paused. */
@Composable
internal fun rememberWallpaperWavePhase(animate: Boolean): FloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    if (animate) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        LifecycleResumeEffect(context) {
            val powerManager = context.getSystemService(PowerManager::class.java)
            var animation: Job? = null

            fun updatePowerMode() {
                if (powerManager?.isPowerSaveMode == true) {
                    animation?.cancel()
                    animation = null
                } else if (animation == null) {
                    val startPhase = phase.floatValue
                    val startTime = SystemClock.uptimeMillis()
                    animation = scope.launch {
                        while (isActive) {
                            delay(WaterFrameIntervalMs)
                            val elapsed = (SystemClock.uptimeMillis() - startTime) % WaterCycleMs
                            phase.floatValue = (startPhase + elapsed * FullTurn / WaterCycleMs) % FullTurn
                        }
                    }
                }
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = updatePowerMode()
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            updatePowerMode()
            onPauseOrDispose {
                animation?.cancel()
                context.unregisterReceiver(receiver)
            }
        }
    }
    return phase
}
