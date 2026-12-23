package com.nexora.optix

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.util.concurrent.Executors

/** Box in 0..1 preview coordinates. */
data class Subject(val label: String, val score: Float, val box: RectF)
data class Scene(val subjects: List<Subject> = emptyList(), val hands: List<List<Offset>> = emptyList(),
    val faces: List<RectF> = emptyList())

private fun overlap(a: RectF, b: RectF): Float {
    val w = maxOf(0f, minOf(a.right, b.right) - maxOf(a.left, b.left))
    val h = maxOf(0f, minOf(a.bottom, b.bottom) - maxOf(a.top, b.top))
    val both = w * h
    return both / (a.width() * a.height() + b.width() * b.height() - both)
}

/** Blends a box with its match from the previous frame to reduce jitter. */
private fun steady(new: Subject, old: List<Subject>): Subject {
    val match = old.filter { it.label == new.label }.maxByOrNull { overlap(it.box, new.box) }
        ?: return new
    if (overlap(match.box, new.box) < 0.3f) return new
    fun mix(a: Float, b: Float) = a * 0.4f + b * 0.6f
    return new.copy(box = RectF(
        mix(match.box.left, new.box.left), mix(match.box.top, new.box.top),
        mix(match.box.right, new.box.right), mix(match.box.bottom, new.box.bottom)
    ))
}

/** Use from one background thread only. */
class Detectors(context: Context) : AutoCloseable {
    private fun base(model: String) = BaseOptions.builder().setModelAssetPath(model).build()
    private val objects = ObjectDetector.createFromOptions(context,
        ObjectDetector.ObjectDetectorOptions.builder().setBaseOptions(base("efficientdet_lite0.tflite"))
            .setScoreThreshold(0.45f).setMaxResults(5).build())
    private val hands = HandLandmarker.createFromOptions(context,
        HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(base("hand_landmarker.task"))
            .setNumHands(2).build())

    private val faceDetector = FaceDetection.getClient()

    fun detect(bitmap: Bitmap, previous: Scene): Scene {
        val image = BitmapImageBuilder(bitmap).build()
        val subjects = objects.detect(image).detections().map {
            val category = it.categories().first()
            val box = it.boundingBox()
            steady(Subject(category.categoryName(), category.score(), RectF(
                box.left / bitmap.width, box.top / bitmap.height,
                box.right / bitmap.width, box.bottom / bitmap.height
            )), previous.subjects)
        }
        val points = hands.detect(image).landmarks().map { hand -> hand.map { Offset(it.x(), it.y()) } }
        val faces = Tasks.await(faceDetector.process(InputImage.fromBitmap(bitmap, 0))).map {
            val box = it.boundingBox
            RectF(box.left.toFloat() / bitmap.width, box.top.toFloat() / bitmap.height,
                box.right.toFloat() / bitmap.width, box.bottom.toFloat() / bitmap.height)
        }
        return Scene(subjects, points, faces)
    }

    override fun close() { objects.close(); hands.close(); faceDetector.close() }
}

/** The analyzed bitmap matches what the preview shows: cropped, upright, mirrored for front. */
fun ImageProxy.upright(mirror: Boolean): Bitmap {
    val matrix = Matrix().apply {
        postRotate(imageInfo.rotationDegrees.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(toBitmap(), cropRect.left, cropRect.top,
        cropRect.width(), cropRect.height(), matrix, true)
}

@Composable
fun VisionScreen(front: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context) }
    var scene by remember { mutableStateOf(Scene()) }
    var smart by remember { mutableStateOf(false) }
    var advice by remember { mutableStateOf<Advice?>(null) }
    var picked by remember { mutableStateOf<Area?>(null) }
    fun areas() = scene.subjects.map { Area(it.label, it.box.left, it.box.top, it.box.right, it.box.bottom) }
    LaunchedEffect(scene, smart, picked == null) {
        // Follow the tapped subject from frame to frame.
        val chosen = picked?.let { last ->
            areas().filter { it.label == last.label }
                .minByOrNull { kotlin.math.hypot(it.cx - last.cx, it.cy - last.cy) }
        }
        if (chosen != null) picked = chosen
        advice = if (!smart) null else compose(chosen?.let { listOf(it) } ?: areas(), advice)
    }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        var detectors: Detectors? = null
        var failed = false
        var last = 0L
        controller.setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
        if (front) controller.cameraSelector = androidx.camera.core.CameraSelector.DEFAULT_FRONT_CAMERA
        controller.setImageAnalysisAnalyzer(worker) { proxy ->
            proxy.use {
                // At most about 8 analyses a second to limit heat and battery use.
                if (failed || SystemClock.elapsedRealtime() - last < 120) return@use
                last = SystemClock.elapsedRealtime()
                runCatching {
                    val ready = detectors ?: Detectors(context.applicationContext).also { detectors = it }
                    scene = ready.detect(it.upright(front), scene)
                }.onFailure { e -> failed = true; error = "Detection unavailable: ${e.message}" }
            }
        }
        controller.bindToLifecycle(owner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            worker.execute { detectors?.close() }
            worker.shutdown()
        }
    }

    val paint = remember { Paint().apply { color = android.graphics.Color.WHITE; textSize = 36f } }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { PreviewView(it).apply { this.controller = controller } },
            modifier = Modifier.fillMaxSize())
        val taps = if (!smart) Modifier else Modifier.pointerInput(Unit) {
            detectTapGestures { tap ->
                val x = tap.x / size.width
                val y = tap.y / size.height
                // Tapping empty space returns to automatic selection.
                picked = areas().filter { x in it.left..it.right && y in it.top..it.bottom }
                    .minByOrNull { it.size }
            }
        }
        Canvas(Modifier.fillMaxSize().then(taps)) {
            val cyan = Color(0xFF19D3F3)
            advice?.let {
                val t = it.target
                drawRect(
                    if (it.good) Color.Green else Color.White,
                    Offset(t.left * size.width, t.top * size.height),
                    Size(t.width * size.width, t.height * size.height),
                    style = Stroke(5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 16f)))
                )
            }
            // Smart Frame hides the detection boxes to keep the preview clear.
            if (!smart) for (s in scene.subjects) {
                val x = s.box.left * size.width
                val y = s.box.top * size.height
                drawRect(cyan, Offset(x, y), Size(s.box.width() * size.width, s.box.height() * size.height),
                    style = Stroke(3f))
                drawContext.canvas.nativeCanvas.drawText(
                    "${s.label} ${(s.score * 100).toInt()}%", x + 8f, y + 40f, paint)
            }
            if (!smart) for (face in scene.faces) drawRect(
                Color(0xFFB39DFF), Offset(face.left * size.width, face.top * size.height),
                Size(face.width() * size.width, face.height() * size.height), style = Stroke(3f))
            for (hand in scene.hands) for (p in hand)
                drawCircle(Color(0xFFB39DFF), 8f, Offset(p.x * size.width, p.y * size.height))
        }
        Column(Modifier.safeDrawingPadding().padding(8.dp).glass().padding(8.dp)) {
            TextButton(onClick = onBack) { Text("Back") }
            TextButton(onClick = { smart = !smart }) {
                Text(if (smart) "Smart Frame on" else "Smart Frame off")
            }
            error?.let { Text(it, color = Color.Red) }
            if (smart) {
                HorizonLevel()
                val current = advice
                val ratio = controller.zoomState.value?.zoomRatio ?: 1f
                Text(when {
                    current == null -> "Point at a person or object"
                    current.good -> "Good framing"
                    else -> current.tips.joinToString(", ") + if (current.zoom > 1.15f)
                        String.format(java.util.Locale.US, " to about %.1f×", ratio * current.zoom) else ""
                }, color = Color.White)
            }
        }
    }
}
