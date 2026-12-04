package dev.glasscast.app.launcher.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Full parallax travel reached at ~22 degrees of tilt from the adaptive neutral angle.
private const val MaxTiltRadians = 0.38f
private const val BaselineAdaptRate = 0.014f
private const val SmoothFactor = 0.16f

/**
 * Returns a smooth, normalized `[-1, 1]` 2D tilt offset driven by the hardware gyro/accelerometer
 * fusion sensor ([Sensor.TYPE_GAME_ROTATION_VECTOR]).
 *
 * Uses a slowly adapting neutral baseline (iPhone-style) so holding the phone at any comfortable
 * angle automatically re-centers parallax travel, and unregisters completely when [enabled] is false.
 */
@Composable
internal fun rememberGyroParallax(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val offset = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context, enabled) {
        if (!enabled) {
            offset.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || sensor == null) {
            offset.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }

        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var initialized = false
        var baseRoll = 0f
        var basePitch = 0f
        var smoothX = 0f
        var smoothY = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                val pitch = orientation[1]
                val roll = orientation[2]

                if (!initialized) {
                    baseRoll = roll
                    basePitch = pitch
                    initialized = true
                    return
                }

                val dRoll = wrapAngle(roll - baseRoll)
                val dPitch = wrapAngle(pitch - basePitch)

                // Slowly pull the neutral baseline toward the user's current holding posture.
                baseRoll = wrapAngle(baseRoll + dRoll * BaselineAdaptRate)
                basePitch = wrapAngle(basePitch + dPitch * BaselineAdaptRate)

                // Move wallpaper opposite to device tilt to create natural depth behind icons.
                val targetX = (-dRoll / MaxTiltRadians).coerceIn(-1f, 1f)
                val targetY = (dPitch / MaxTiltRadians).coerceIn(-1f, 1f)

                smoothX += (targetX - smoothX) * SmoothFactor
                smoothY += (targetY - smoothY) * SmoothFactor
                offset.value = Offset(smoothX, smoothY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return offset
}

private fun wrapAngle(radians: Float): Float {
    val wrapped = atan2(sin(radians.toDouble()), cos(radians.toDouble())).toFloat()
    return if (wrapped.isNaN() || wrapped < -PI || wrapped > PI) 0f else wrapped
}
