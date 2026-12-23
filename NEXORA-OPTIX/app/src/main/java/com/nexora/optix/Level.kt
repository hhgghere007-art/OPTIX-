package com.nexora.optix

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlin.math.*

/** Horizon tilt from the gravity sensor. Hidden when there is no sensor or the phone lies flat. */
@Composable
fun HorizonLevel() {
    val context = LocalContext.current
    var tilt by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(Unit) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                tilt = if (hypot(x, y) < 5f) null else {
                    val angle = Math.toDegrees(atan2(x, y).toDouble())
                    (angle - (angle / 90).roundToInt() * 90).roundToInt()
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager.unregisterListener(listener) }
    }
    tilt?.let {
        Text(if (abs(it) <= 1) "Level" else "Tilted ${abs(it)}°",
            color = if (abs(it) <= 1) Color.Green else Color.White)
    }
}
