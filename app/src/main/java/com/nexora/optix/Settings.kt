package com.nexora.optix

import android.content.Context
import androidx.camera.core.ImageCapture
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class Settings(context: Context) {
    private val store = context.getSharedPreferences("optix", Context.MODE_PRIVATE)
    private fun flag(key: String) = store.getBoolean(key, false)
    private fun put(key: String, value: Boolean) = store.edit().putBoolean(key, value).apply()

    var front get() = flag("front"); set(v) = put("front", v)
    var video get() = flag("video"); set(v) = put("video", v)
    var grid get() = flag("grid"); set(v) = put("grid", v)
    var haptic get() = flag("haptic"); set(v) = put("haptic", v)
    var fastCapture get() = flag("fast"); set(v) = put("fast", v)
    var glass get() = store.getInt("glass", 2); set(v) = store.edit().putInt("glass", v).apply()
    var timer get() = store.getInt("timer", 0); set(v) = store.edit().putInt("timer", v).apply()
    var flash get() = store.getInt("flash", ImageCapture.FLASH_MODE_OFF)
        set(v) = store.edit().putInt("flash", v).apply()
}

@Composable
private fun Choice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    var current by remember { mutableIntStateOf(selected) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Color.White)
        TextButton(onClick = { current = (current + 1) % options.size; onSelect(current) }) {
            Text(options[current])
        }
    }
}

@Composable
fun SettingsScreen(settings: Settings, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        val onOff = listOf("Off", "On")
        fun bit(b: Boolean) = if (b) 1 else 0
        Choice("Default camera", listOf("Rear", "Front"), bit(settings.front)) { settings.front = it == 1 }
        Choice("Default mode", listOf("Photo", "Video"), bit(settings.video)) { settings.video = it == 1 }
        Choice("Photo priority", listOf("Quality", "Speed"), bit(settings.fastCapture)) { settings.fastCapture = it == 1 }
        Choice("Grid", onOff, bit(settings.grid)) { settings.grid = it == 1 }
        Choice("Shutter vibration", onOff, bit(settings.haptic)) { settings.haptic = it == 1 }
        val timers = listOf(0, 3, 10)
        Choice("Timer", listOf("Off", "3 s", "10 s"), timers.indexOf(settings.timer).coerceAtLeast(0)) {
            settings.timer = timers[it]
        }
        Choice("Glass level", listOf("0", "1", "2", "3", "4"), settings.glass) { settings.glass = it }
        // ImageCapture flash constants: auto = 0, on = 1, off = 2
        Choice("Flash", listOf("Auto", "On", "Off"), settings.flash) { settings.flash = it }
    }
}
