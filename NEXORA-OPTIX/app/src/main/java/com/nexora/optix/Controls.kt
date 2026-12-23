package com.nexora.optix

import androidx.camera.core.ZoomState
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Observer
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ThirdsGrid() = Canvas(Modifier.fillMaxSize()) {
    val line = Color.White.copy(alpha = 0.4f)
    for (i in 1..2) {
        val x = size.width * i / 3
        val y = size.height * i / 3
        drawLine(line, Offset(x, 0f), Offset(x, size.height), 2f)
        drawLine(line, Offset(0f, y), Offset(size.width, y), 2f)
    }
}

/** Zoom and exposure sliders. Each is shown only when the bound camera supports it. */
@Composable
fun Adjustments(controller: LifecycleCameraController, preview: PreviewView) {
    var zoom by remember { mutableStateOf<ZoomState?>(null) }
    var range by remember { mutableStateOf<IntRange?>(null) }
    var step by remember { mutableFloatStateOf(0f) }
    var index by remember { mutableIntStateOf(0) }

    DisposableEffect(controller, preview) {
        val zoomObserver = Observer<ZoomState> { zoom = it }
        val streamObserver = Observer<PreviewView.StreamState> { state ->
            val exposure = controller.cameraInfo?.exposureState
            if (state == PreviewView.StreamState.STREAMING && exposure != null) {
                range = if (exposure.isExposureCompensationSupported)
                    exposure.exposureCompensationRange.lower..exposure.exposureCompensationRange.upper
                else null
                step = exposure.exposureCompensationStep.toFloat()
                index = exposure.exposureCompensationIndex
            }
        }
        controller.zoomState.observeForever(zoomObserver)
        preview.previewStreamState.observeForever(streamObserver)
        onDispose {
            controller.zoomState.removeObserver(zoomObserver)
            preview.previewStreamState.removeObserver(streamObserver)
        }
    }

    zoom?.let {
        if (it.maxZoomRatio > it.minZoomRatio) {
            Text(String.format(Locale.US, "Zoom %.1f×", it.zoomRatio), color = Color.White)
            Slider(value = it.linearZoom, onValueChange = { v -> controller.setLinearZoom(v) })
        }
    }
    val r = range
    if (r == null) Text("Exposure control unavailable", color = Color.Gray)
    else {
        Text(String.format(Locale.US, "Exposure %+.1f EV", index * step), color = Color.White)
        Slider(
            value = index.toFloat(),
            valueRange = r.first.toFloat()..r.last.toFloat(),
            onValueChange = { v ->
                index = v.roundToInt()
                controller.cameraControl?.setExposureCompensationIndex(index)
            }
        )
    }
}
