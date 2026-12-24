package org.ekusa.ekusapp.feature.posts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import org.ekusa.ekusapp.feature.status.InstantComposer

@Composable
fun CreatePostScreen(viewModel: SocialFeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf("post") }
    var body by rememberSaveable { mutableStateOf("") }
    var visibility by rememberSaveable { mutableStateOf("public") }
    var comments by rememberSaveable { mutableStateOf("everyone") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = uri.toString()
    }
    LaunchedEffect(state.info) {
        if (state.info == "Post shared.") { body = ""; photo = null }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(EkusBrandColors.loginGradient)).padding(22.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Create", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Share with the EKUSA community", style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = mode == "post", onClick = { mode = "post" },
                label = { Text("Post") }, leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            )
            FilterChip(
                selected = mode == "instant", onClick = { mode = "instant" },
                label = { Text("Instant") }, leadingIcon = { Icon(Icons.Outlined.Bolt, contentDescription = null) },
            )
        }
        if (mode == "instant") {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) { InstantComposer() }
            }
        } else {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("New post", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = body, onValueChange = { body = it.take(2200) },
                        label = { Text("What is happening?") }, minLines = 4, maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("${body.length}/2200", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (photo != null) {
                            AsyncImage(model = Uri.parse(photo ?: ""), contentDescription = "Post photo preview", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text("Add a photo to your post", color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                    Row {
                        TextButton(enabled = !state.saving, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text(if (photo == null) "Choose photo" else "Change photo")
                        }
                        if (photo != null) TextButton(enabled = !state.saving, onClick = { photo = null }) { Text("Remove") }
                    }
                    Text("JPEG, PNG or WebP · up to 4 MB", style = MaterialTheme.typography.bodySmall)
                    Text("Audience", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("public" to "Everyone", "followers" to "Followers").forEach { (value, label) ->
                            FilterChip(selected = visibility == value, onClick = { visibility = value }, label = { Text(label) })
                        }
                    }
                    Text("Who can comment", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("everyone" to "Everyone", "followers" to "Followers", "disabled" to "Off").forEach { (value, label) ->
                            FilterChip(selected = comments == value, onClick = { comments = value }, label = { Text(label) })
                        }
                    }
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving && (body.isNotBlank() || photo != null),
                onClick = { viewModel.createPost(body, visibility, comments, photo?.let(Uri::parse)) },
            ) {
                if (state.saving) CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                else Text("Share post")
            }
        }
    }
}
