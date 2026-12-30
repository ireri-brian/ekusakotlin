package org.ekusa.ekusapp.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.graphics.ImageDecoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ekusa.ekusapp.feature.status.prepareCameraPhoto
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun FullScreenPhotoEditor(initial: Uri?, onDone: (Uri) -> Unit, onClose: () -> Unit, storyMode: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by rememberSaveable { mutableStateOf(initial?.toString()) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var rotation by rememberSaveable { mutableIntStateOf(0) }
    var brightness by rememberSaveable { mutableFloatStateOf(0f) }
    var square by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("Original") }
    var caption by rememberSaveable { mutableStateOf("") }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun choose(uri: Uri) {
        source = uri.toString(); rotation = 0; brightness = 0f; square = false; filter = "Original"; caption = ""; error = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::choose) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val output = pending
        pending = null
        if (success && output != null) scope.launch {
            busy = true
            try { choose(prepareCameraPhoto(context, Uri.parse(output))) }
            catch (_: Exception) { error = "Could not prepare camera photo." }
            finally { runCatching { context.contentResolver.delete(Uri.parse(output), null, null) }; busy = false }
        } else if (output != null) runCatching { context.contentResolver.delete(Uri.parse(output), null, null) }
    }
    LaunchedEffect(source) {
        bitmap = null; preview = null
        val uri = source?.let(Uri::parse) ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    val ratio = maxOf(info.size.width, info.size.height) / 2048f
                    if (ratio > 1) decoder.setTargetSize((info.size.width / ratio).roundToInt(), (info.size.height / ratio).roundToInt())
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                } else context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        if (bitmap == null) error = "Could not open photo."
    }
    LaunchedEffect(bitmap, rotation, brightness, square, filter, caption) {
        val image = bitmap ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) { transformPhoto(image, rotation, brightness, square, filter, caption) }
    }
    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF101116)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose, enabled = !busy) { Text("Cancel", color = Color.White) }
                Text(if (storyMode) "Story editor" else "Photo editor", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(72.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val image = preview
                if (image != null) Image(image.asImageBitmap(), "Edited photo preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else if ((source != null && error == null) || busy) CircularProgressIndicator()
                else Text("Take a photo or choose from gallery", color = Color.White)
            }
            if (bitmap != null) {
                if (storyMode) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf("Original", "Vivid", "Mono", "Warm").forEach { option ->
                            TextButton(onClick = { filter = option }) {
                                Text(option, color = if (filter == option) Color(0xFF9DC2FF) else Color.White)
                            }
                        }
                    }
                    OutlinedTextField(caption, { caption = it.take(60) }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Story text", color = Color.LightGray) },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                }
                Text("Brightness", color = Color.White)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -60f..60f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { rotation = (rotation + 90) % 360 }) { Text("Rotate") }
                    TextButton(onClick = { square = !square }) { Text(if (square) "Square ✓" else "Square") }
                    TextButton(onClick = { rotation = 0; brightness = 0f; square = false; filter = "Original"; caption = "" }) { Text("Reset") }
                }
            }
            error?.let { Text(it, color = Color(0xFFFFB4AB)) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(enabled = !busy, onClick = {
                    try {
                        val dir = File(context.cacheDir, "instant").apply { mkdirs() }
                        val file = File.createTempFile("editor_", ".jpg", dir)
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".instant-files", file)
                        pending = uri.toString(); camera.launch(uri)
                    } catch (_: Exception) { error = "Could not open camera." }
                }) { Text("Camera") }
                OutlinedButton(enabled = !busy, onClick = {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Gallery") }
            }
            Button(enabled = preview != null && !busy, onClick = {
                val image = preview ?: return@Button
                scope.launch {
                    busy = true
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            File.createTempFile("edited-", ".jpg", context.cacheDir).also { file ->
                                var quality = 90
                                do {
                                    file.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, quality, it)) }
                                    quality -= 10
                                } while (file.length() > IMAGE_LIMIT && quality >= 40)
                                check(file.length() <= IMAGE_LIMIT)
                            }.let(Uri::fromFile)
                        }.getOrNull()
                    }
                    busy = false
                    if (result != null) onDone(result) else error = "Could not save within 4 MB."
                }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (busy) "Saving…" else "Use photo")
            }
        }
    }
}

private fun transformPhoto(input: Bitmap, rotation: Int, brightness: Float, square: Boolean, filter: String, caption: String): Bitmap {
    val rotated = if (rotation == 0) input else Bitmap.createBitmap(input, 0, 0, input.width, input.height,
        Matrix().apply { postRotate(rotation.toFloat()) }, true)
    val side = min(rotated.width, rotated.height)
    val cropped = if (square) Bitmap.createBitmap(rotated, (rotated.width - side) / 2, (rotated.height - side) / 2, side, side) else rotated
    if (brightness == 0f && filter == "Original" && caption.isBlank()) return cropped
    val result = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
    val matrix = ColorMatrix().apply {
        setSaturation(when (filter) { "Mono" -> 0f; "Vivid" -> 1.5f; else -> 1f })
        val warm = if (filter == "Warm") 12f else 0f
        postConcat(ColorMatrix(floatArrayOf(1f,0f,0f,0f,brightness+warm, 0f,1f,0f,0f,brightness, 0f,0f,1f,0f,brightness-warm, 0f,0f,0f,1f,0f)))
    }
    val canvas = BitmapCanvas(result)
    canvas.drawBitmap(cropped, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) })
    if (caption.isNotBlank()) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = cropped.width / 18f
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 2f, 2f, android.graphics.Color.BLACK)
        }
        val width = paint.measureText(caption)
        if (width > cropped.width * .9f) paint.textSize *= cropped.width * .9f / width
        canvas.drawText(caption, cropped.width / 2f, cropped.height * .82f, paint)
    }
    return result
}
