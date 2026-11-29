package com.dragonball.scouter.camera.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

data class Tilt(val x: Float, val y: Float)

/** Compass heading in degrees from the rotation vector, smoothed. */
@Composable
fun rememberHeading(): State<Float> {
    val context = LocalContext.current
    val heading = remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val r = FloatArray(9); val o = FloatArray(3); val remapped = FloatArray(9)
        var smooth = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, e.values)
                SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Y, remapped)
                SensorManager.getOrientation(remapped, o)
                val deg = ((Math.toDegrees(o[0].toDouble()) + 360.0) % 360.0).toFloat()
                smooth = if (smooth.isNaN()) deg else {
                    var diff = deg - smooth
                    if (diff > 180) diff -= 360 else if (diff < -180) diff += 360
                    ((smooth + diff * 0.15f) + 360f) % 360f
                }
                heading.floatValue = smooth
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
    return heading
}

/** Small tilt values (-1..1) from the gyroscope-based rotation vector, for lens parallax. */
@Composable
fun rememberTilt(): State<Tilt> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Tilt(0f, 0f)) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        var vx = 0f; var vy = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                // Integrate angular velocity with a leak so the lens drifts back to center.
                // Map device axes to screen axes so parallax follows the display in landscape too.
                @Suppress("DEPRECATION")
                val rotation = (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
                val (gx, gy) = when (rotation) {
                    Surface.ROTATION_90 -> -e.values[0] to e.values[1]
                    Surface.ROTATION_180 -> -e.values[1] to -e.values[0]
                    Surface.ROTATION_270 -> e.values[0] to -e.values[1]
                    else -> e.values[1] to e.values[0]
                }
                vx = (vx * 0.9f + gx * 0.08f).coerceIn(-1f, 1f)
                vy = (vy * 0.9f + gy * 0.08f).coerceIn(-1f, 1f)
                tilt.value = Tilt(vx, vy)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
    return tilt
}

@Suppress("unused")
fun rotationToDegrees(rotation: Int) = when (rotation) {
    Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0
}
