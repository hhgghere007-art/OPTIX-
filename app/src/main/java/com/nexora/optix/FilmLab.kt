package com.nexora.optix

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

private fun decode(context: Context, uri: Uri, limit: Int): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val long = max(info.size.width, info.size.height)
        val scale = min(1f, limit.toFloat() / long)
        decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

private fun render(source: Bitmap, e: Edit): Bitmap {
    val turn = Matrix().apply {
        if (e.flip) postScale(-1f, 1f)
        postRotate(90f * e.turns)
    }
    val turned = Bitmap.createBitmap(source, 0, 0, source.width, source.height, turn, true)
    val w = turned.width
    val h = turned.height
    // Straighten, scaled up just enough to hide the empty corners.
    val angle = e.straighten * 15f
    val rad = abs(Math.toRadians(angle.toDouble()))
    val cover = (cos(rad) + sin(rad) * max(w.toDouble() / h, h.toDouble() / w)).toFloat()
    val straight = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(straight).apply {
        rotate(angle, w / 2f, h / 2f)
        scale(cover, cover, w / 2f, h / 2f)
        drawBitmap(turned, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
    }
    val ratio = listOf(w.toFloat() / h, 1f, 0.8f, 16f / 9)[e.crop]
    val cw = min(w, (h * ratio).toInt())
    val ch = min(h, (w / ratio).toInt())
    val left = (w - cw) / 2
    val top = (h - ch) / 2
    val result = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
    val row = IntArray(cw)
    for (y in 0 until ch) {
        straight.getPixels(row, 0, cw, left, top + y, cw, 1)
        val dy = (y - ch / 2f) / (ch / 2f)
        for (x in 0 until cw) {
            val dx = (x - cw / 2f) / (cw / 2f)
            row[x] = tone(row[x], e, (dx * dx + dy * dy) / 2)
        }
        result.setPixels(row, 0, cw, 0, y, cw, 1)
    }
    return if (e.sharpness > 0f) sharpen(result, e.sharpness) else result
}

/** Adds back each pixel's difference from its four neighbours. Edge pixels are left as they are. */
private fun sharpen(source: Bitmap, amount: Float): Bitmap {
    val w = source.width
    val h = source.height
    val result = source.copy(Bitmap.Config.ARGB_8888, true)
    var above = IntArray(w)
    var here = IntArray(w)
    var below = IntArray(w)
    val out = IntArray(w)
    for (y in 1 until h - 1) {
        source.getPixels(above, 0, w, 0, y - 1, w, 1)
        source.getPixels(here, 0, w, 0, y, w, 1)
        source.getPixels(below, 0, w, 0, y + 1, w, 1)
        here.copyInto(out)
        for (x in 1 until w - 1) {
            var pixel = -0x1000000
            for (shift in intArrayOf(16, 8, 0)) {
                fun c(p: Int) = p shr shift and 255
                val centre = c(here[x])
                val detail = 4 * centre - c(above[x]) - c(below[x]) - c(here[x - 1]) - c(here[x + 1])
                pixel = pixel or ((centre + detail * amount * 0.5f).toInt().coerceIn(0, 255) shl shift)
            }
            out[x] = pixel
        }
        result.setPixels(out, 0, w, 0, y, w, 1)
    }
    return result
}

/** Keeps capture details. Orientation is already applied to the pixels, and location is not copied. */
private fun copyExif(context: Context, from: Uri, to: Uri) {
    val resolver = context.contentResolver
    val source = resolver.openInputStream(from)?.use { ExifInterface(it) } ?: return
    resolver.openFileDescriptor(to, "rw")?.use { file ->
        val target = ExifInterface(file.fileDescriptor)
        listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_ISO_SPEED_RATINGS, ExifInterface.TAG_FOCAL_LENGTH
        ).forEach { tag -> source.getAttribute(tag)?.let { target.setAttribute(tag, it) } }
        target.saveAttributes()
    }
}

private fun export(context: Context, bitmap: Bitmap, quality: Int, from: Uri) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "OPTIX_EDIT_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/NEXORA OPTIX")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(resolver.openOutputStream(uri)).use {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it))
        }
        runCatching { copyExif(context, from, uri) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    } catch (e: Throwable) {
        resolver.delete(uri, null, null)
        throw e
    }
}

private val TOOLS: List<Triple<String, (Edit) -> Float, (Edit, Float) -> Edit>> = listOf(
    Triple("Exposure", { it.exposure }, { e, v -> e.copy(exposure = v) }),
    Triple("Brightness", { it.brightness }, { e, v -> e.copy(brightness = v) }),
    Triple("Contrast", { it.contrast }, { e, v -> e.copy(contrast = v) }),
    Triple("Highlights", { it.highlights }, { e, v -> e.copy(highlights = v) }),
    Triple("Shadows", { it.shadows }, { e, v -> e.copy(shadows = v) }),
    Triple("Saturation", { it.saturation }, { e, v -> e.copy(saturation = v) }),
    Triple("Temperature", { it.temperature }, { e, v -> e.copy(temperature = v) }),
    Triple("Tint", { it.tint }, { e, v -> e.copy(tint = v) }),
    Triple("Vignette", { it.vignette }, { e, v -> e.copy(vignette = v) }),
    Triple("Sharpness", { it.sharpness }, { e, v -> e.copy(sharpness = v.coerceAtLeast(0f)) }),
    Triple("Straighten", { it.straighten }, { e, v -> e.copy(straighten = v) })
)

@Composable
private fun Strip(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), content = content)

@Composable
fun FilmLabScreen(uri: Uri, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf(listOf(Edit())) }
    var index by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf(Edit()) }
    var tool by remember { mutableIntStateOf(0) }
    var original by remember { mutableStateOf(false) }
    var quality by remember { mutableIntStateOf(95) }
    var saving by remember { mutableStateOf(false) }

    val source by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { decode(context, uri, 900) }.getOrNull() }
    }
    val preview by produceState<Bitmap?>(null, source, edit, original) {
        val s = source ?: return@produceState
        value = withContext(Dispatchers.Default) { if (original) s else render(s, edit) }
    }
    fun commit(next: Edit) {
        edit = next
        if (next != history[index]) {
            history = history.take(index + 1) + next
            index++
        }
    }
    fun go(to: Int) { index = to; edit = history[to] }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Strip {
            TextButton(onClick = onBack) { Text("Back") }
            TextButton(onClick = { go(index - 1) }, enabled = index > 0) { Text("Undo") }
            TextButton(onClick = { go(index + 1) }, enabled = index < history.lastIndex) { Text("Redo") }
            TextButton(onClick = { commit(Edit()) }) { Text("Reset") }
            TextButton(onClick = { original = !original }) { Text(if (original) "Show edit" else "Show original") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            preview?.let { Image(it.asImageBitmap(), "Preview", Modifier.fillMaxSize()) }
                ?: Text("Loading photo", Modifier.padding(16.dp))
        }
        val (name, get, set) = TOOLS[tool]
        Text("$name ${(get(edit) * 100).roundToInt()}", Modifier.padding(horizontal = 16.dp))
        Slider(get(edit), { edit = set(edit, it) }, Modifier.padding(horizontal = 16.dp),
            valueRange = -1f..1f, onValueChangeFinished = { commit(edit) })
        Strip { TOOLS.forEachIndexed { i, t -> TextButton(onClick = { tool = i }, enabled = i != tool) { Text(t.first) } } }
        Strip {
            PRESETS.forEach { (label, p) ->
                TextButton(onClick = {
                    commit(p.copy(straighten = edit.straighten, turns = edit.turns, flip = edit.flip, crop = edit.crop, sharpness = edit.sharpness))
                }) { Text(label) }
            }
        }
        Strip {
            TextButton(onClick = { commit(edit.copy(turns = (edit.turns + 1) % 4)) }) { Text("Rotate") }
            TextButton(onClick = { commit(edit.copy(flip = !edit.flip)) }) { Text("Flip") }
            TextButton(onClick = { commit(edit.copy(crop = (edit.crop + 1) % 4)) }) {
                Text("Crop: " + listOf("Original", "1:1", "4:5", "16:9")[edit.crop])
            }
            TextButton(onClick = { quality = if (quality == 95) 80 else 95 }) { Text("Quality $quality") }
            TextButton(enabled = !saving && source != null, onClick = {
                saving = true
                val chosen = edit
                scope.launch {
                    // Capped at 4096 px on the long side to avoid running out of memory.
                    val result = withContext(Dispatchers.IO) {
                        runCatching { export(context, render(decode(context, uri, 4096), chosen), quality, uri) }
                    }
                    saving = false
                    val message = if (result.isSuccess) "Saved as a new photo" else "Export failed"
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }) { Text(if (saving) "Saving" else "Export") }
        }
    }
}
