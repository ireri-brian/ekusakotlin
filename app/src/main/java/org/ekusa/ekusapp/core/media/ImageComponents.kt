package org.ekusa.ekusapp.core.media

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip

@Composable
fun ImagePickerButton(selected: Uri?, onSelected: (Uri?) -> Unit, enabled: Boolean = true) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSelected(uri)
    }
    Column {
        TextButton(enabled = enabled, onClick = { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text(if (selected == null) "Add photo" else "Change photo")
        }
        if (selected != null) {
            AsyncImage(model = selected, contentDescription = "Selected photo", modifier = Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit)
            TextButton(enabled = enabled, onClick = { onSelected(null) }) { Text("Remove photo") }
        }
    }
}

@Composable
fun RemoteImage(key: String, modifier: Modifier = Modifier, description: String = "Shared photo", contentScale: ContentScale = ContentScale.Fit, publicCache: Boolean = false, showStatus: Boolean = false) {
    val context = LocalContext.current.applicationContext
    var attempt by remember(key) { mutableIntStateOf(0) }
    var failed by remember(key, attempt) { mutableStateOf(false) }
    var bitmap by remember(key, publicCache, attempt) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(key, context, publicCache, attempt) {
        val result = runCatching { if (publicCache) imageStore(context).publicBitmap(key) else imageStore(context).bitmap(key) }.getOrNull()
        bitmap = result
        failed = result == null
    }
    bitmap?.let { Image(it.asImageBitmap(), description, modifier, contentScale = contentScale) }
    if (bitmap == null && showStatus) Box(modifier.heightIn(min = 80.dp), contentAlignment = Alignment.Center) {
        if (failed) TextButton(onClick = { attempt++ }) { Text("Photo unavailable · Retry") }
        else org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.matchParentSize())
    }
}

@Composable
fun MemberAvatar(memberId: String, name: String) {
    val context = LocalContext.current.applicationContext
    val key by produceState<String?>(null, memberId, context) {
        value = runCatching { imageStore(context).links("profile", listOf(memberId))[memberId] }.getOrNull()
    }
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(name.firstOrNull()?.uppercase() ?: "E", color = MaterialTheme.colorScheme.onPrimaryContainer)
        key?.let { RemoteImage(it, Modifier.size(40.dp).clip(CircleShape), "$name's profile photo") }
    }
}
