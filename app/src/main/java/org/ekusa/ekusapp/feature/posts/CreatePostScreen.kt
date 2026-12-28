package org.ekusa.ekusapp.feature.posts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import org.ekusa.ekusapp.core.design.CreateSpark
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import org.ekusa.ekusapp.core.design.EkusDesign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.core.media.FullScreenPhotoEditor
import org.ekusa.ekusapp.core.media.MemberAvatar
import org.ekusa.ekusapp.feature.status.InstantComposer

@Composable
fun CreatePostScreen(initialMode: String = "choose", viewModel: SocialFeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by rememberSaveable(initialMode) { mutableStateOf(initialMode) }
    var body by rememberSaveable { mutableStateOf("") }
    var visibility by rememberSaveable { mutableStateOf("public") }
    var comments by rememberSaveable { mutableStateOf("everyone") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var extraPhotos by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { selected ->
        val all = (listOfNotNull(photo) + extraPhotos + selected.map(Uri::toString)).distinct().take(10)
        photo = all.firstOrNull()
        extraPhotos = ArrayList(all.drop(1))
    }
    var editingPhoto by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.loadComposerProfile() }
    LaunchedEffect(state.info, state.saving) {
        if (submitted && !state.saving && state.info == "Post shared.") {
            body = ""; photo = null; extraPhotos = arrayListOf(); submitted = false
        }
        if (!state.saving && state.error != null) submitted = false
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Create", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Share with your community", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (mode == "post") Button(enabled = !state.saving && (body.isNotBlank() || photo != null),
                onClick = {
                    viewModel.clearFeedback()
                    submitted = true
                    viewModel.createPost(body, visibility, comments, photos = (listOfNotNull(photo) + extraPhotos).map(Uri::parse))
                }) { Text(if (state.saving) "Posting…" else "Post") }
        }
        if (mode == "choose") {
            Box(Modifier.fillMaxWidth().height(136.dp).clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(EkusBrandColors.loginGradient)).padding(18.dp)) {
                CreateSpark(Modifier.align(Alignment.CenterEnd).size(94.dp), Color.White, active = true)
                Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.64f)) {
                    Text("CREATE STUDIO", color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.labelSmall)
                    Text("Share your moment", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            Text("What would you like to share?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            CreationChoice("Community post", "Text and photos for your feed", Icons.Outlined.Edit,
                MaterialTheme.colorScheme.primaryContainer) { mode = "post" }
            CreationChoice("Instant story", "A photo that lasts 24 hours", Icons.Outlined.Bolt,
                MaterialTheme.colorScheme.tertiaryContainer) { mode = "instant" }
        } else {
            TextButton(onClick = { mode = "choose" }) { Text("Creation options") }
        }
        if (mode == "instant") {
            InstantComposer(openCameraImmediately = true)
        } else if (mode == "post") {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.composerProfile?.let { MemberAvatar(it.id, it.fullName) }
                        Column {
                            Text(state.composerProfile?.fullName ?: "Your post", fontWeight = FontWeight.SemiBold)
                            Text(if (visibility == "public") "Public" else "Followers", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedTextField(value = body, onValueChange = { body = it.take(2200) },
                        placeholder = { Text("Share a highlight from your day…") }, minLines = 4, maxLines = 10,
                        modifier = Modifier.fillMaxWidth())
                    if (photo != null) {
                        Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface)) {
                            AsyncImage(model = Uri.parse(photo ?: ""), contentDescription = "Post photo preview",
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(EkusBrandColors.loginGradient)),
                            contentAlignment = Alignment.Center) {
                            Text("Add a photo to your post", color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editingPhoto = true }, enabled = !state.saving) {
                            Icon(Icons.Outlined.AddPhotoAlternate, null)
                            Text(if (photo == null) "  Add photo" else "  Edit photo")
                        }
                        TextButton(enabled = !state.saving && (if (photo == null) 0 else 1) + extraPhotos.size < 10,
                            onClick = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text("Select photos")
                        }
                        if (photo != null) TextButton(onClick = {
                            photo = extraPhotos.firstOrNull()
                            extraPhotos = ArrayList(extraPhotos.drop(1))
                        }) { Text("Remove") }
                    }
                    if (extraPhotos.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            extraPhotos.forEach { uri ->
                                Box {
                                    AsyncImage(model = Uri.parse(uri), contentDescription = "Additional post photo",
                                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                                    Text("×", Modifier.align(Alignment.TopEnd).background(MaterialTheme.colorScheme.surface)
                                        .clickable { extraPhotos = ArrayList(extraPhotos.filterNot { it == uri }) }.padding(4.dp))
                                }
                            }
                        }
                    }
                    Text("JPEG, PNG or WebP · up to 4 MB", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${body.length}/2200", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Audience", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("public" to "Everyone", "followers" to "Followers").forEach { (value, label) ->
                    FilterChip(selected = visibility == value, onClick = { visibility = value }, label = { Text(label) })
                }
            }
            Text("Who can comment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("everyone" to "Everyone", "followers" to "Followers", "disabled" to "Off").forEach { (value, label) ->
                    FilterChip(selected = comments == value, onClick = { comments = value }, label = { Text(label) })
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
    if (editingPhoto) FullScreenPhotoEditor(initial = photo?.let(Uri::parse),
        onDone = { photo = it.toString(); editingPhoto = false }, onClose = { editingPhoto = false })
}

@Composable
private fun CreationChoice(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = EkusDesign.hairline(alpha = 0.7f),
        shadowElevation = 2.dp,
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(color),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
