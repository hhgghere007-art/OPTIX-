package com.nexora.optix

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.view.LifecycleCameraController
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import kotlin.math.exp
import kotlin.math.ln

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun ManualControls(controller: LifecycleCameraController) {
    val info = controller.cameraInfo ?: return
    val control = controller.cameraControl ?: return
    val camera = remember { Camera2CameraInfo.from(info) }
    val sensor = camera.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        ?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
    val isoRange = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    val timeRange = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    val nearest = camera.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

    var iso by remember { mutableStateOf<Float?>(null) }
    var nanos by remember { mutableFloatStateOf(16_666_666f) }
    var focus by remember { mutableStateOf<Float?>(null) }
    val balances = listOf(1 to "Auto", 2 to "Incandescent", 3 to "Fluorescent", 5 to "Daylight", 6 to "Cloudy")
        .filter { (mode, _) ->
            camera.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.contains(mode) == true
        }
    var balance by remember { mutableIntStateOf(0) }
    val canHdr = camera.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES)
        ?.contains(CameraMetadata.CONTROL_SCENE_MODE_HDR) == true
    var hdr by remember { mutableStateOf(false) }
    val canLock = camera.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true
    var locked by remember { mutableStateOf(false) }

    fun apply() {
        val options = CaptureRequestOptions.Builder()
        balances.getOrNull(balance)?.let { (mode, _) ->
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, mode)
        }
        if (hdr) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE)
            options.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_HDR)
        }
        if (locked) options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
        iso?.let {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            options.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, it.toInt())
            options.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, nanos.toLong())
        }
        focus?.let {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            options.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, it)
        }
        Camera2CameraControl.from(control).setCaptureRequestOptions(options.build())
    }
    DisposableEffect(Unit) { onDispose { Camera2CameraControl.from(control).clearCaptureRequestOptions() } }

    if (sensor && isoRange != null && timeRange != null) {
        val lowIso = isoRange.lower.toFloat()
        Text(iso?.let { "ISO ${it.toInt()}" } ?: "ISO auto (move to set)", color = Color.White)
        Slider(iso ?: lowIso, { iso = it; hdr = false; apply() }, valueRange = lowIso..isoRange.upper.toFloat())
        if (iso != null) {
            // Log scale; capped at 1/4 s so the preview stays usable.
            val low = ln(timeRange.lower.toFloat())
            val high = ln(minOf(timeRange.upper, 250_000_000L).toFloat())
            Text("Shutter 1/${(1e9f / nanos).toInt()} s", color = Color.White)
            Slider(ln(nanos).coerceIn(low, high), { nanos = exp(it); apply() }, valueRange = low..high)
        }
    } else Text("Manual ISO and shutter not supported", color = Color.Gray)

    if (nearest > 0f) {
        Text(if (focus == null) "Focus auto (move to set)" else "Manual focus (far to near)", color = Color.White)
        Slider(focus ?: 0f, { focus = it; hdr = false; apply() }, valueRange = 0f..nearest)
    } else Text("Manual focus not supported", color = Color.Gray)

    if (balances.size > 1) TextButton(onClick = { balance = (balance + 1) % balances.size; hdr = false; apply() }) {
        Text("White balance: ${balances[balance].second}")
    }
    if (canLock) TextButton(onClick = { locked = !locked; apply() }) {
        Text(if (locked) "Exposure locked" else "Exposure unlocked")
    }
    if (canHdr) TextButton(onClick = { hdr = !hdr; iso = null; focus = null; balance = 0; apply() }) {
        Text(if (hdr) "HDR scene on" else "HDR scene off")
    }
    TextButton(onClick = { iso = null; focus = null; balance = 0; hdr = false; locked = false; apply() }) { Text("Reset to auto") }
}
