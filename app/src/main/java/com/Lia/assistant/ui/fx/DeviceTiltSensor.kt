package com.Lia.assistant.ui.fx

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
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion

@Composable
fun rememberDeviceTilt(): State<Offset> {
    val reducedMotion = LocalNovaReducedMotion.current
    val ctx = LocalContext.current
    val tiltState = remember { mutableStateOf(Offset.Zero) }

    if (reducedMotion) {
        tiltState.value = Offset.Zero
        return tiltState
    }

    DisposableEffect(ctx) {
        val sensorManager = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accel == null) {
            onDispose { }
        } else {
            var filteredX = 0f
            var filteredY = 0f
            val alpha = 0.12f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val nx = (-event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    val ny = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                    filteredX += alpha * (nx - filteredX)
                    filteredY += alpha * (ny - filteredY)
                    tiltState.value = Offset(filteredX, filteredY)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }
    return tiltState
}
