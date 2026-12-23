package com.example.tyuiuclient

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Lifecycle-aware device tilt parallax state returning normalized Offset(x, y) in [-1f, 1f].
 * Uses TYPE_ROTATION_VECTOR with TYPE_ACCELEROMETER fallback, low-pass filtered for 60+ fps smoothness,
 * and automatically unregisters on ON_PAUSE to save battery and prevent sensor leaks.
 */
@Composable
fun rememberParallaxTilt(enabled: Boolean = true): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tiltState = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(enabled, lifecycleOwner) {
        if (!enabled) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val activeSensor = rotationSensor ?: accelSensor

        if (sensorManager == null || activeSensor == null) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }

        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var smoothX = 0f
        var smoothY = 0f
        var baselinePitch: Float? = null
        var baselineRoll: Float? = null
        var isRegistered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX: Float
                val rawY: Float

                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    val pitch = orientation[1] // forward/back tilt
                    val roll = orientation[2]  // left/right tilt

                    if (baselinePitch == null) {
                        baselinePitch = pitch
                        baselineRoll = roll
                    }
                    // Slowly adapt baseline so holding phone at any angle feels natural
                    baselinePitch = baselinePitch!! * 0.992f + pitch * 0.008f
                    baselineRoll = baselineRoll!! * 0.992f + roll * 0.008f

                    rawX = ((roll - baselineRoll!!) / 0.45f).coerceIn(-1f, 1f)
                    rawY = ((pitch - baselinePitch!!) / 0.45f).coerceIn(-1f, 1f)
                } else {
                    // Accelerometer fallback
                    rawX = (-event.values[0] / 5.5f).coerceIn(-1f, 1f)
                    rawY = ((event.values[1] - 4.5f) / 5.5f).coerceIn(-1f, 1f)
                }

                // Low-pass filter for silky motion without jitter
                val alpha = 0.12f
                smoothX += alpha * (rawX - smoothX)
                smoothY += alpha * (rawY - smoothY)
                tiltState.value = Offset(smoothX, smoothY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (!isRegistered) {
                sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_GAME)
                isRegistered = true
            }
        }

        fun unregister() {
            if (isRegistered) {
                sensorManager.unregisterListener(listener)
                isRegistered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return tiltState
}
