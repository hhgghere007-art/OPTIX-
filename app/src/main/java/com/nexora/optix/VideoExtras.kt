package com.nexora.optix

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.Environment
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.view.LifecycleCameraController
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.*
import androidx.compose.runtime.*

fun hasSpace() = Environment.getExternalStorageDirectory().usableSpace > 200L * 1024 * 1024

/** Stabilization and frame rate, shown only if the camera reports support. */
@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun VideoExtras(controller: LifecycleCameraController) {
    val info = controller.cameraInfo ?: return
    val control = controller.cameraControl ?: return
    val camera = Camera2CameraInfo.from(info)
    val canStabilize = camera.getCameraCharacteristic(
        CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
    )?.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON) == true
    val can60 = camera.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        ?.contains(Range(60, 60)) == true
    var stable by remember { mutableStateOf(false) }
    var fast by remember { mutableStateOf(false) }

    fun apply() {
        val options = CaptureRequestOptions.Builder()
        if (stable) options.setCaptureRequestOption(
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)
        if (fast) options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(60, 60))
        Camera2CameraControl.from(control).setCaptureRequestOptions(options.build())
    }
    DisposableEffect(Unit) { onDispose { Camera2CameraControl.from(control).clearCaptureRequestOptions() } }

    Row {
        if (canStabilize) TextButton(onClick = { stable = !stable; apply() }) {
            Text(if (stable) "Stabilization on" else "Stabilization off")
        }
        if (can60) TextButton(onClick = { fast = !fast; apply() }) {
            Text(if (fast) "60 FPS requested" else "Default FPS")
        }
    }
}
