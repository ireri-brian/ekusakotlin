package org.ekusa.ekusapp.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun ProfilePhotoCrop(onCrop: (Uri) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Uri?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var side by remember { mutableFloatStateOf(1f) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { source = uri; bitmap = null; error = null; zoom = 1f; pan = Offset.Zero }
    }
    LaunchedEffect(source) {
        val uri = source ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                        val ratio = max(info.size.width, info.size.height) / 2048f
                        if (ratio > 1) decoder.setTargetSize((info.size.width / ratio).roundToInt(), (info.size.height / ratio).roundToInt())
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        if (bitmap == null) error = "Could not open this photo."
    }
    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Change profile photo") }
    if (source != null) AlertDialog(
        onDismissRequest = { source = null },
        title = { Text("Crop profile photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Drag to position your photo. Use the slider or pinch to zoom.")
                bitmap?.let { image ->
                    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).onSizeChanged { side = it.width.toFloat() }.pointerInput(image) {
                        detectTransformGestures { _, drag, scale, _ ->
                            val next = (zoom * scale).coerceIn(1f, 5f)
                            val base = max(size.width / image.width.toFloat(), size.height / image.height.toFloat())
                            val xLimit = max(0f, (image.width * base * next - size.width) / 2)
                            val yLimit = max(0f, (image.height * base * next - size.height) / 2)
                            pan = Offset((pan.x + drag.x).coerceIn(-xLimit, xLimit), (pan.y + drag.y).coerceIn(-yLimit, yLimit))
                            zoom = next
                        }
                    }) {
                        val scale = max(size.width / image.width, size.height / image.height) * zoom
                        val w = (image.width * scale).roundToInt()
                        val h = (image.height * scale).roundToInt()
                        drawImage(image.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2 + pan.x).roundToInt(), ((size.height - h) / 2 + pan.y).roundToInt()), dstSize = IntSize(w, h))
                        drawRect(Color.White, style = Stroke(2.dp.toPx()))
                    }
                    Slider(value = zoom, onValueChange = { zoom = it; pan = Offset.Zero }, valueRange = 1f..5f)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { Button(enabled = bitmap != null, onClick = {
            val image = bitmap ?: return@Button
            val scale = max(side / image.width, side / image.height) * zoom
            val size = (side / scale).roundToInt().coerceIn(1, min(image.width, image.height))
            val x = ((image.width - size) / 2f - pan.x / scale).roundToInt().coerceIn(0, image.width - size)
            val y = ((image.height - size) / 2f - pan.y / scale).roundToInt().coerceIn(0, image.height - size)
            scope.launch {
                val uri = withContext(Dispatchers.IO) {
                    runCatching {
                        val cropped = Bitmap.createBitmap(image, x, y, size, size)
                        val result = Bitmap.createScaledBitmap(cropped, min(size, 1024), min(size, 1024), true)
                        File.createTempFile("profile-crop-", ".jpg", context.cacheDir).also { file ->
                            file.outputStream().use { result.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        }.let(Uri::fromFile)
                    }.getOrNull()
                }
                if (uri != null) { source = null; onCrop(uri) } else error = "Could not crop this photo."
            }
        }) { Text("Use photo") } },
        dismissButton = { TextButton(onClick = { source = null }) { Text("Cancel") } },
    )
}
