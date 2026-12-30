package org.ekusa.ekusapp.feature.messaging

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import org.ekusa.ekusapp.core.media.imageStore

@Composable
internal fun ChatPhotoImage(
    modifier: Modifier = Modifier,
    local: Uri? = null,
    key: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    minHeight: androidx.compose.ui.unit.Dp = 110.dp,
    maxHeight: androidx.compose.ui.unit.Dp = 360.dp,
) {
    val context = LocalContext.current.applicationContext
    var retry by remember(local, key) { mutableIntStateOf(0) }
    var failed by remember(local, key, retry) { mutableStateOf(false) }
    var bitmap by remember(key, retry) { mutableStateOf<Bitmap?>(null) }
    val aspectRatio = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }?.coerceIn(.65f, 1.85f) ?: 1.15f
    LaunchedEffect(key, retry) {
        if (key != null) {
            val result = runCatching { imageStore(context).bitmap(key) }.getOrNull()
            bitmap = result
            failed = result == null
        }
    }
    Box(
        modifier
            .aspectRatio(aspectRatio)
            .heightIn(min = minHeight, max = maxHeight)
            .background(Color(0xFF141C21)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            failed -> TextButton(onClick = { retry++ }) { Text("Photo could not load · Retry", color = Color.White) }
            local != null -> AsyncImage(
                model = local,
                contentDescription = "Selected photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onError = { failed = true },
            )
            bitmap != null -> bitmap?.let {
                Image(it.asImageBitmap(), "Chat photo", Modifier.fillMaxSize(), contentScale = contentScale)
            }
            key != null -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            else -> Text("Photo unavailable", color = Color.White)
        }
    }
}

@Composable
internal fun ChatPhotoPreview(
    local: Uri? = null,
    key: String? = null,
    gallery: List<String> = emptyList(),
    caption: String = "",
    onCaption: ((String) -> Unit)? = null,
    once: Boolean = false,
    onOnce: ((Boolean) -> Unit)? = null,
    sending: Boolean = false,
    error: String? = null,
    onSend: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    if (onSend == null && key != null) {
        val photos = gallery.ifEmpty { listOf(key) }
        org.ekusa.ekusapp.core.design.ImmersiveGallery(photos, photos.indexOf(key).coerceAtLeast(0), onClose)
        return
    }
    var selected by remember(key, gallery) { mutableIntStateOf(gallery.indexOf(key).coerceAtLeast(0)) }
    val current = gallery.getOrNull(selected) ?: key
    Dialog(onDismissRequest = { if (!sending) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF101116)).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = !sending, onClick = onClose) { Text("Close", color = Color.White) }
                Spacer(Modifier.weight(1f))
                Text(if (onSend != null) "Photo preview" else "Chat photo", color = Color.White)
            }
            Box(Modifier.fillMaxWidth().weight(1f).pointerInput(gallery, selected) {
                var distance = 0f
                detectHorizontalDragGestures(onDragStart = { distance = 0f },
                    onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
                    onDragEnd = {
                        if (distance < -48.dp.toPx() && selected < gallery.lastIndex) selected++
                        else if (distance > 48.dp.toPx() && selected > 0) selected--
                    })
            }) { ChatPhotoImage(Modifier.fillMaxSize(), local, current) }
            if (gallery.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = selected > 0, onClick = { selected-- }) { Text("Previous") }
                Text("${selected + 1} / ${gallery.size}", color = Color.White)
                TextButton(enabled = selected < gallery.lastIndex, onClick = { selected++ }) { Text("Next") }
            }
            if (onCaption != null) {
                OutlinedTextField(value = caption, onValueChange = onCaption, enabled = !sending,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text("Add a caption") }, maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            }
            if (error != null) Text(error, color = Color(0xFFFFB4AB))
            if (onSend != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onOnce != null) {
                    Checkbox(checked = once, onCheckedChange = onOnce, enabled = !sending)
                    Text("View once", color = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Button(enabled = !sending, onClick = onSend) {
                    if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text("Send")
                }
            }
        }
    }
}
