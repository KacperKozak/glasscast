package dev.glasscast.app.launcher.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

// Full travel at roughly 22 degrees from the starting pose.
private const val MaxTiltRadians = 0.38f
private const val SmoothFactor = 0.16f
private const val TiltDeadZoneRadians = 0.012f
private const val MinTiltChange = 0.004f

/** Normalized tilt shared by the wallpaper photo parallax and Fluted optics. */
@Composable
internal fun rememberWallpaperTilt(enabled: Boolean, isActive: Boolean): State<Offset> {
    val context = LocalContext.current
    val tilt = remember(context, enabled) { mutableStateOf(Offset.Zero) }

    if (enabled && isActive) {
        LifecycleResumeEffect(context) {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val start = tilt.value
            val rotation = FloatArray(9)
            var neutralZ: FloatArray? = null
            var smoothed = start

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.values.size < 3) return
                    SensorManager.getRotationMatrixFromVector(rotation, event.values)
                    if (rotation.any { !it.isFinite() }) return

                    val reference = neutralZ
                    if (reference == null) {
                        neutralZ = floatArrayOf(rotation[2], rotation[5], rotation[8])
                        return
                    }

                    // The last row of the relative rotation gives pitch and roll. Measuring
                    // against the starting pose avoids the Euler singularity near upright.
                    val x = reference[0] * rotation[0] + reference[1] * rotation[3] + reference[2] * rotation[6]
                    val y = reference[0] * rotation[1] + reference[1] * rotation[4] + reference[2] * rotation[7]
                    val z = reference[0] * rotation[2] + reference[1] * rotation[5] + reference[2] * rotation[8]
                    val target = Offset(
                        (start.x + normalizedTilt(atan2(x, z))).coerceIn(-1f, 1f),
                        (start.y + normalizedTilt(-asin(y.coerceIn(-1f, 1f)))).coerceIn(-1f, 1f),
                    )
                    smoothed += (target - smoothed) * SmoothFactor
                    if ((smoothed - tilt.value).getDistance() >= MinTiltChange) {
                        tilt.value = smoothed
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            val registered = manager?.run {
                val gameRotation = getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                val gameRegistered = gameRotation != null &&
                    registerListener(listener, gameRotation, SensorManager.SENSOR_DELAY_GAME)
                if (gameRegistered) {
                    true
                } else {
                    val rotationSensor = getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                    rotationSensor != null && registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
                }
            } ?: false

            if (!registered) tilt.value = Offset.Zero
            onPauseOrDispose {
                if (registered) manager?.unregisterListener(listener)
            }
        }
    }

    return tilt
}

private fun normalizedTilt(radians: Float): Float =
    if (abs(radians) < TiltDeadZoneRadians) 0f else radians / MaxTiltRadians
