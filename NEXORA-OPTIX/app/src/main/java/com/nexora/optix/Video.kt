package com.nexora.optix

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.DynamicRange
import androidx.camera.video.*
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.video.AudioConfig
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale

@SuppressLint("MissingPermission") // audio is enabled only after the permission check
@Composable
fun VideoControls(controller: LifecycleCameraController, ready: Boolean, onRecording: (Boolean) -> Unit) {
    val context = LocalContext.current
    var recording by remember { mutableStateOf<Recording?>(null) }
    var paused by remember { mutableStateOf(false) }
    var seconds by remember { mutableLongStateOf(0L) }
    var quality by remember { mutableStateOf("Auto quality") }
    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    var mic by remember { mutableStateOf(hasMic()) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LaunchedEffect(Unit) { if (!mic) askMic.launch(Manifest.permission.RECORD_AUDIO) }
    DisposableEffect(Unit) { onDispose { recording?.stop(); onRecording(false) } }

    fun start() {
        if (!hasSpace()) { toast("Storage is almost full"); return }
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "OPTIX_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/NEXORA OPTIX")
        }
        val output = MediaStoreOutputOptions.Builder(
            context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()
        runCatching {
            mic = hasMic()
            recording = controller.startRecording(
                output, AudioConfig.create(mic), ContextCompat.getMainExecutor(context)
            ) { event ->
                seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000
                if (event is VideoRecordEvent.Finalize) {
                    recording = null
                    paused = false
                    onRecording(false)
                    toast(if (event.hasError()) "Recording ended with error ${event.error}" else "Video saved")
                }
            }
            onRecording(true)
        }.onFailure { toast("Could not start recording") }
    }

    fun cycleQuality() {
        val info = controller.cameraInfo ?: return
        val list = Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
        if (list.isEmpty()) return
        val names = mapOf(Quality.UHD to "4K", Quality.FHD to "1080p", Quality.HD to "720p", Quality.SD to "480p")
        val next = list[(list.indexOfFirst { names[it] == quality } + 1) % list.size]
        controller.videoCaptureQualitySelector =
            QualitySelector.from(next, FallbackStrategy.lowerQualityOrHigherThan(next))
        quality = names[next] ?: "Auto quality"
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (recording != null) Text(
            String.format(Locale.US, "%02d:%02d%s", seconds / 60, seconds % 60, if (paused) " paused" else ""),
            color = Color.Red
        )
        if (!mic) Text("No audio", color = Color.Gray)
        Button(
            onClick = { recording?.stop() ?: start() }, enabled = ready, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
            contentPadding = PaddingValues(0.dp), modifier = Modifier.size(72.dp)
        ) { Text(if (recording == null) "Rec" else "Stop", color = Color.White) }
        val active = recording
        if (active == null) TextButton(onClick = ::cycleQuality, enabled = ready) { Text(quality) }
        else TextButton(onClick = {
            if (paused) active.resume() else active.pause()
            paused = !paused
        }) { Text(if (paused) "Resume" else "Pause") }
    }
}
