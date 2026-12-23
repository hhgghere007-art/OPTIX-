package com.nexora.optix

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.util.concurrent.Executors

private val MODEL_POINTS = listOf(11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28)
private val BONES = listOf(0 to 1, 0 to 2, 2 to 4, 1 to 3, 3 to 5, 0 to 6, 1 to 7, 6 to 7,
    6 to 8, 8 to 10, 7 to 9, 9 to 11)

private data class Frame(val people: List<List<Joint?>> = emptyList(), val width: Int = 1, val height: Int = 1)

private fun DrawScope.skeleton(joints: List<Joint?>, color: Color, stroke: Float) {
    fun at(i: Int) = joints.getOrNull(i)?.let { Offset(it.x * size.width, it.y * size.height) }
    for ((a, b) in BONES) drawLine(color, at(a) ?: continue, at(b) ?: continue, stroke)
}

@Composable
fun PoseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context) }
    val store = remember { context.getSharedPreferences("optix", Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(store.getStringSet("poses", null)?.toSet() ?: emptySet()) }
    var category by remember { mutableStateOf("Portrait") }
    var selected by remember { mutableStateOf(POSES.first()) }
    var frame by remember { mutableStateOf(Frame()) }
    var error by remember { mutableStateOf<String?>(null) }
    var front by remember { mutableStateOf(false) }
    LaunchedEffect(front) {
        val wanted = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        runCatching { controller.cameraSelector = wanted }.onFailure { front = false }
    }

    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        var model: PoseLandmarker? = null
        var failed = false
        var last = 0L
        controller.setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
        controller.setImageAnalysisAnalyzer(worker) { proxy ->
            proxy.use {
                if (failed || SystemClock.elapsedRealtime() - last < 150) return@use
                last = SystemClock.elapsedRealtime()
                runCatching {
                    val ready = model ?: PoseLandmarker.createFromOptions(context.applicationContext,
                        PoseLandmarker.PoseLandmarkerOptions.builder()
                            .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
                            .setNumPoses(2).build()
                    ).also { created -> model = created }
                    val bitmap = it.upright(false)
                    val people = ready.detect(BitmapImageBuilder(bitmap).build()).landmarks().map { points ->
                        MODEL_POINTS.map { i ->
                            val p = points[i]
                            if (p.visibility().orElse(0f) < 0.5f) null else Joint(p.x(), p.y())
                        }
                    }
                    frame = Frame(people, bitmap.width, bitmap.height)
                }.onFailure { e -> failed = true; error = "Pose detection unavailable: ${e.message}" }
            }
        }
        controller.bindToLifecycle(owner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            worker.execute { model?.close() }
            worker.shutdown()
        }
    }

    // Left to right on screen, matching the order of the couple references.
    val people = frame.people.sortedBy { p -> p.filterNotNull().map { if (front) 1f - it.x else it.x }.average() }
    val status = selected.people.mapIndexed { n, target ->
        val who = if (selected.people.size > 1) "Person ${n + 1}: " else ""
        val live = people.getOrNull(n)?.map { j -> j?.let { Joint(it.x * frame.width, it.y * frame.height) } }
        val result = live?.let { match(it, target) }
        who + when {
            result == null -> "not found"
            result.compared * 2 < result.total -> "show more of the body"
            else -> "${result.aligned} of ${result.compared} limbs aligned" + (result.tip?.let { ". $it" } ?: "")
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { PreviewView(it).apply { this.controller = controller } },
            modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) { frame.people.forEach { person ->
            val shownJoints = if (front) person.map { j -> j?.let { Joint(1f - it.x, it.y) } } else person
            skeleton(shownJoints, Color(0xFFB39DFF), 6f)
        } }
        Column(Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(8.dp).glass().padding(8.dp)) {
            TextButton(onClick = onBack) { Text("Back") }
            TextButton(onClick = { front = !front }) { Text(if (front) "Use rear camera" else "Use front camera") }
            status.forEach { Text(it, color = Color.White) }
            error?.let { Text(it, color = Color.Red) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .safeDrawingPadding().glass()) {
            Row {
                listOf("Portrait", "Full body", "Couple", "Saved").forEach { name ->
                    TextButton(onClick = { category = name }, enabled = category != name) { Text(name) }
                }
            }
            val shown = POSES.filter { if (category == "Saved") it.name in favorites else it.category == category }
            if (shown.isEmpty()) Text("No saved poses yet.", Modifier.padding(16.dp), color = Color.Gray)
            LazyRow {
                items(shown) { item ->
                    Column(Modifier.width(96.dp).clickable { selected = item }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Row {
                            item.people.forEach { joints ->
                                Canvas(Modifier.size((80 / item.people.size).dp, 80.dp)) {
                                    val color = if (selected == item) Color(0xFF19D3F3) else Color.LightGray
                                    skeleton(joints, color, 4f)
                                    drawCircle(color, size.width * 0.1f, Offset(size.width / 2, size.height * 0.12f))
                                }
                            }
                        }
                        Text(item.name, color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            TextButton(onClick = {
                favorites = if (selected.name in favorites) favorites - selected.name else favorites + selected.name
                store.edit().putStringSet("poses", favorites).apply()
            }) { Text(if (selected.name in favorites) "Remove from saved" else "Save ${selected.name}") }
        }
    }
}
