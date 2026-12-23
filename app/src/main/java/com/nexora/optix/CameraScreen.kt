package com.nexora.optix

import android.content.ContentValues
import android.content.res.Configuration
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CameraScreen(settings: Settings, onOpen: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val controller = remember { LifecycleCameraController(context) }
    var front by rememberSaveable { mutableStateOf(settings.front) }
    var flash by rememberSaveable { mutableIntStateOf(settings.flash) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var timer by rememberSaveable { mutableIntStateOf(settings.timer) }
    var grid by rememberSaveable { mutableStateOf(settings.grid) }
    var video by rememberSaveable { mutableStateOf(settings.video) }
    var recording by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val preview = remember { PreviewView(context).apply { this.controller = controller } }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun has(selector: CameraSelector) = ready && controller.hasCamera(selector)

    DisposableEffect(owner) {
        controller.setEnabledUseCases(LifecycleCameraController.IMAGE_CAPTURE)
        controller.imageCaptureMode = if (settings.fastCapture) ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            else ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        controller.bindToLifecycle(owner)
        controller.initializationFuture.addListener({
            runCatching { controller.initializationFuture.get() }
                .onSuccess { ready = true }
                .onFailure { toast("Camera could not start") }
        }, executor)
        onDispose { controller.unbind() }
    }
    LaunchedEffect(ready, front) {
        val wanted = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (has(wanted)) controller.cameraSelector = wanted
    }
    LaunchedEffect(video) {
        controller.setEnabledUseCases(
            if (video) LifecycleCameraController.VIDEO_CAPTURE else LifecycleCameraController.IMAGE_CAPTURE
        )
    }
    LaunchedEffect(front, video) { manual = false }
    LaunchedEffect(flash) { controller.imageCaptureFlashMode = flash }

    fun capture() {
        if (!hasSpace()) { busy = false; toast("Storage is almost full"); return }
        busy = true
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "OPTIX_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/NEXORA OPTIX")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        runCatching {
            controller.takePicture(output, executor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    busy = false; toast("Photo saved")
                }
                override fun onError(e: ImageCaptureException) {
                    busy = false; toast("Capture failed: ${e.message}")
                }
            })
        }.onFailure { busy = false; toast("Camera is not ready") }
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val flashLabel = when (flash) {
        ImageCapture.FLASH_MODE_ON -> "Flash on"
        ImageCapture.FLASH_MODE_AUTO -> "Flash auto"
        else -> "Flash off"
    }
    val flashButton = @Composable {
        TextButton(onClick = {
            flash = when (flash) {
                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                else -> ImageCapture.FLASH_MODE_OFF
            }
        }) { Text(flashLabel) }
    }
    val shutter = @Composable {
        Button(
            onClick = {
                busy = true
                if (settings.haptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    for (s in timer downTo 1) { countdown = s; delay(1000) }
                    countdown = 0
                    capture()
                }
            }, enabled = ready && !busy, shape = CircleShape,
            border = BorderStroke(4.dp, Color(0xFF19D3F3)),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
            modifier = Modifier.size(72.dp)
        ) {}
    }
    val switchButton = @Composable {
        TextButton(onClick = { front = !front }, enabled = !recording && !busy && has(CameraSelector.DEFAULT_FRONT_CAMERA)) {
            Text(if (front) "Rear" else "Front")
        }
    }

    Box(Modifier.fillMaxSize()) {
        // PreviewView with a controller provides pinch-to-zoom and tap-to-focus.
        AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
        if (grid) ThirdsGrid()
        if (countdown > 0) Text(
            "$countdown", color = Color.White, style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.align(Alignment.Center)
        )
        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding()
                .padding(start = 8.dp, end = if (landscape) 120.dp else 8.dp).glass().padding(8.dp)
        ) {
            Row {
                TextButton(onClick = { video = false }, enabled = video && !recording) { Text("Photo") }
                TextButton(onClick = { video = true }, enabled = !video && !busy) { Text("Video") }
                if (!video) TextButton(onClick = { manual = !manual }, enabled = ready) {
                    Text(if (manual) "Close manual" else "Manual")
                }
            }
            Row {
                if (!video) TextButton(onClick = { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 } }, enabled = !busy) {
                    Text(if (timer == 0) "Timer off" else "Timer ${timer}s")
                }
                TextButton(onClick = { grid = !grid }) { Text(if (grid) "Grid on" else "Grid off") }
            }
            Row {
                TextButton(onClick = { onOpen("vision") }, enabled = !recording && !busy) { Text("Vision") }
                TextButton(onClick = { onOpen("pose") }, enabled = !recording && !busy) { Text("Pose") }
                TextButton(onClick = { onOpen("gallery") }, enabled = !recording && !busy) { Text("Gallery") }
                TextButton(onClick = { onOpen("settings") }, enabled = !recording && !busy) { Text("Settings") }
            }
            if (manual) ManualControls(controller)
            else Adjustments(controller, preview)
            if (video && ready) key(front) { VideoExtras(controller) }
        }
        if (landscape) Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().safeDrawingPadding().padding(8.dp).glass().padding(8.dp),
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally
        ) { if (video) VideoControls(controller, ready) { recording = it }
            else { flashButton(); shutter() }
            switchButton() }
        else Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(8.dp).glass().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
        ) { if (video) VideoControls(controller, ready) { recording = it }
            else { flashButton(); shutter() }
            switchButton() }
    }
}
