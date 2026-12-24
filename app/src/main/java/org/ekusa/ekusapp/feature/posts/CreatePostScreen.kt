package org.ekusa.ekusapp.feature.posts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import org.ekusa.ekusapp.core.media.ImagePickerButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

@Composable
fun CreatePostScreen(viewModel: SocialFeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var body by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("public") }
    var comments by remember { mutableStateOf("everyone") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(state.info) { if (state.info == "Post shared.") { body = ""; photo = null } }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Create a post", style = MaterialTheme.typography.headlineSmall)
        Text("Share a thought with the EKUSA community.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(body, { body = it.take(2200) }, label = { Text("What’s happening?") }, minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth())
        ImagePickerButton(photo, { photo = it }, enabled = !state.saving)
        Text("JPEG, PNG or WebP · up to 4 MB", style = MaterialTheme.typography.bodySmall)
        Text("Audience", style = MaterialTheme.typography.titleSmall)
        Row {
            TextButton(onClick = { visibility = "public" }) { Text(if (visibility == "public") "✓ Everyone" else "Everyone") }
            TextButton(onClick = { visibility = "followers" }) { Text(if (visibility == "followers") "✓ Followers" else "Followers") }
        }
        Text("Comments", style = MaterialTheme.typography.titleSmall)
        Row {
            TextButton(onClick = { comments = "everyone" }) { Text(if (comments == "everyone") "✓ Everyone" else "Everyone") }
            TextButton(onClick = { comments = "followers" }) { Text(if (comments == "followers") "✓ Followers" else "Followers") }
            TextButton(onClick = { comments = "disabled" }) { Text(if (comments == "disabled") "✓ Off" else "Off") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Button(enabled = !state.saving && (body.isNotBlank() || photo != null), onClick = { viewModel.createPost(body, visibility, comments, photo) }) {
            if (state.saving) CircularProgressIndicator() else Text("Share post")
        }
    }
}
