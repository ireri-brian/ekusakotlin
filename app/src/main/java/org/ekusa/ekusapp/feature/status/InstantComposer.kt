package org.ekusa.ekusapp.feature.status

import android.net.Uri
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ekusa.ekusapp.core.media.IMAGE_LIMIT
import org.ekusa.ekusapp.core.media.FullScreenPhotoEditor
import java.io.File

@Composable
fun InstantComposer(
    viewModel: PhotoStatusViewModel = hiltViewModel(),
    onPublished: () -> Unit = {},
    openCameraImmediately: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var shared by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    fun discardCamera(value: String?) {
        if (value != null) {
            val uri = Uri.parse(value)
            if (uri.authority == "${context.packageName}.instant-files") {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val output = pendingCamera
        pendingCamera = null
        if (success && output != null) {
            preparing = true
            scope.launch {
                try {
                    val prepared = prepareCameraPhoto(context, Uri.parse(output))
                    discardCamera(selected)
                    selected = prepared.toString()
                    editing = true
                    shared = false
                } catch (error: Exception) {
                    cameraError = "Could not prepare the camera photo. Try choosing a photo."
                } finally {
                    discardCamera(output)
                    preparing = false
                }
            }
        } else discardCamera(output)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            discardCamera(selected)
            selected = uri.toString()
            editing = true
            shared = false
        }
    }

    fun launchCamera() {
        cameraError = null
        try {
            val directory = File(context.cacheDir, "instant").apply { mkdirs() }
            val file = File.createTempFile("story_", ".jpg", directory)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.instant-files", file)
            pendingCamera = uri.toString()
            camera.launch(uri)
        } catch (_: Exception) {
            discardCamera(pendingCamera)
            pendingCamera = null
            cameraError = "Could not open the camera. Try choosing a photo."
        }
    }

    LaunchedEffect(openCameraImmediately) {
        if (openCameraImmediately && selected == null) launchCamera()
    }

    LaunchedEffect(state.published) {
        if (state.published) {
            discardCamera(selected)
            selected = null
            shared = true
            viewModel.consumePublished()
            onPublished()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Instant", style = MaterialTheme.typography.titleLarge)
        Text("Share a photo story with the community for 24 hours.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            val selectedUri = selected
            if (selectedUri != null) {
                AsyncImage(model = Uri.parse(selectedUri), contentDescription = "Instant preview", modifier = Modifier.fillMaxWidth().height(190.dp), contentScale = ContentScale.Fit)
            } else {
                Text("Choose a photo or take one", color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !state.saving && !preparing, onClick = ::launchCamera) {
                androidx.compose.material3.Icon(Icons.Outlined.CameraAlt, contentDescription = null)
                Text(" Camera")
            }
            OutlinedButton(enabled = !state.saving && !preparing, onClick = {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                androidx.compose.material3.Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                Text(" Gallery")
            }
        }
        Text("JPEG, PNG or WebP · up to 4 MB", style = MaterialTheme.typography.bodySmall)
        cameraError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (preparing) Text("Preparing photo...", color = MaterialTheme.colorScheme.primary)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (shared) Text("Your instant was shared.", color = MaterialTheme.colorScheme.primary)
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = selected != null && !state.saving && !preparing,
            onClick = { selected?.let { viewModel.publish(Uri.parse(it)) } },
        ) {
            if (state.saving) CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
            else Text("Share instant")
        }
        if (selected != null) Row {
            TextButton(enabled = !state.saving && !preparing, onClick = { editing = true }) { Text("Edit photo") }
            TextButton(enabled = !state.saving && !preparing, onClick = { discardCamera(selected); selected = null }) { Text("Remove photo") }
        }
    }
    if (editing) FullScreenPhotoEditor(
        initial = selected?.let(Uri::parse), storyMode = true,
        onDone = { discardCamera(selected); selected = it.toString(); editing = false },
        onClose = { editing = false },
    )
}

internal suspend fun prepareCameraPhoto(context: Context, source: Uri): Uri = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0)
    var sample = 1
    while (bounds.outWidth / sample > 2560 || bounds.outHeight / sample > 2560) sample *= 2
    val orientation = resolver.openInputStream(source)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL
    var bitmap = resolver.openInputStream(source)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("Could not read the camera photo.")
    val angle = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (angle != 0f) {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(angle) }, true)
        if (rotated !== bitmap) bitmap.recycle()
        bitmap = rotated
    }
    val directory = File(context.cacheDir, "instant").apply { mkdirs() }
    val output = File.createTempFile("prepared_", ".jpg", directory)
    try {
        var quality = 90
        do {
            output.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) }
            quality -= 10
        } while (output.length() > IMAGE_LIMIT && quality >= 50)
        check(output.length() <= IMAGE_LIMIT)
        FileProvider.getUriForFile(context, "${context.packageName}.instant-files", output)
    } catch (error: Exception) {
        output.delete()
        throw error
    } finally {
        bitmap.recycle()
    }
}
