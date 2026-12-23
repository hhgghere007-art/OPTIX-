package com.nexora.optix

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.Size
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Media(val uri: Uri, val name: String, val bytes: Long, val added: Long, val video: Boolean)

private fun load(context: Context): List<Media> {
    fun query(base: Uri, video: Boolean): List<Media> {
        val columns = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED
        )
        val found = mutableListOf<Media>()
        context.contentResolver.query(
            base, columns, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("DCIM/NEXORA OPTIX%"), null
        )?.use {
            while (it.moveToNext()) found += Media(
                Uri.withAppendedPath(base, it.getLong(0).toString()),
                it.getString(1).orEmpty(), it.getLong(2), it.getLong(3), video
            )
        }
        return found
    }
    return (query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false) +
        query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)).sortedByDescending { it.added }
}

@Composable
private fun thumbnail(uri: Uri, size: Int): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, uri, size) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(size, size), null).asImageBitmap() }
                .getOrNull()
        }
    }
    return image
}

@Composable
fun GalleryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Media?>(null) }
    val items by produceState<List<Media>?>(null, version) {
        value = withContext(Dispatchers.IO) { runCatching { load(context) }.getOrDefault(emptyList()) }
    }
    var editing by remember { mutableStateOf<Uri?>(null) }
    editing?.let { uri ->
        val close = { editing = null; open = null; version++ }
        BackHandler { close() }
        FilmLabScreen(uri) { close() }
        return
    }
    var filter by remember { mutableIntStateOf(0) }
    var oldest by remember { mutableStateOf(false) }
    val selected = open
    if (selected != null) {
        BackHandler { open = null }
        Viewer(selected, onEdit = { editing = selected.uri }, onClose = { open = null }, onDeleted = { open = null; version++ })
        return
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row {
            TextButton(onClick = onBack) { Text("Back") }
            TextButton(onClick = { filter = (filter + 1) % 3 }) { Text(listOf("All", "Photos", "Videos")[filter]) }
            TextButton(onClick = { oldest = !oldest }) { Text(if (oldest) "Oldest first" else "Newest first") }
        }
        val shown = items.orEmpty().filter { filter == 0 || it.video == (filter == 2) }
            .let { if (oldest) it.asReversed() else it }
        if (items?.isEmpty() == true) Text("No photos or videos yet. Take one to see it here.",
            Modifier.padding(16.dp), color = Color.Gray)
        LazyVerticalGrid(GridCells.Adaptive(110.dp)) {
            items(shown, key = { it.uri.toString() }) { item ->
                Box(Modifier.aspectRatio(1f).padding(1.dp).clickable { open = item }) {
                    thumbnail(item.uri, 320)?.let { Image(it, item.name, Modifier.fillMaxSize()) }
                    if (item.video) Text("Video", Modifier.align(Alignment.BottomStart), color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun Viewer(item: Media, onEdit: () -> Unit, onClose: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row {
            TextButton(onClick = onClose) { Text("Back") }
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND)
                    .setType(if (item.video) "video/mp4" else "image/jpeg")
                    .putExtra(Intent.EXTRA_STREAM, item.uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, "Share"))
            }) { Text("Share") }
            TextButton(onClick = { confirm = true }) { Text("Delete") }
            if (!item.video) TextButton(onClick = onEdit) { Text("Edit") }
        }
        Text("${item.name}, ${Formatter.formatShortFileSize(context, item.bytes)}",
            Modifier.padding(horizontal = 16.dp), color = Color.Gray)
        if (item.video) AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { c ->
            VideoView(c).apply {
                setVideoURI(item.uri)
                setMediaController(MediaController(c).also { it.setAnchorView(this) })
                setOnPreparedListener { start() }
            }
        }) else thumbnail(item.uri, 2048)?.let {
            Image(it, item.name, Modifier.fillMaxWidth().weight(1f)
                .pointerInput(item.uri) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
                    }
                }
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y))
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete this file?") },
        text = { Text("This can’t be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                runCatching { context.contentResolver.delete(item.uri, null, null) }
                    .onSuccess { onDeleted() }
                    .onFailure { Toast.makeText(context, "Could not delete", Toast.LENGTH_SHORT).show() }
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}
