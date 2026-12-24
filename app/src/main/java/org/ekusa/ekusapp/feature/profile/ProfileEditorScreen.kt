package org.ekusa.ekusapp.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.media.ImagePickerButton
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ProfileEditorScreen(userId: String, viewModel: ProfileEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var name by remember(state.profile?.id) { mutableStateOf(state.profile?.fullName.orEmpty()) }
    var username by remember(state.profile?.id) { mutableStateOf(state.profile?.username.orEmpty()) }
    var bio by remember(state.profile?.id) { mutableStateOf(state.profile?.bio.orEmpty()) }
    var isPrivate by remember(state.profile?.id) { mutableStateOf(state.profile?.visibility == "private") }

    LaunchedEffect(userId) { viewModel.load(userId) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Member profile", style = MaterialTheme.typography.titleLarge)
        if (state.loading) CircularProgressIndicator()
        state.profile?.let {
            it.avatarObjectKey?.let { key -> RemoteImage(key, Modifier.size(96.dp).clip(CircleShape), "Profile photo") }
            ImagePickerButton(null, { uri -> if (uri != null) viewModel.updatePhoto(uri) }, enabled = !state.saving)
            Text("JPEG, PNG or WebP · up to 4 MB", style = MaterialTheme.typography.bodySmall)
            if (state.followRequests.isNotEmpty()) {
                Text("Follow requests", style = MaterialTheme.typography.titleMedium)
                state.followRequests.forEach { request ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(request.fullName, style = MaterialTheme.typography.bodyMedium)
                            Text("@${request.username}", style = MaterialTheme.typography.bodySmall)
                        }
                        androidx.compose.material3.TextButton(onClick = { viewModel.respondToRequest(request, false) }) { Text("Decline") }
                        androidx.compose.material3.TextButton(onClick = { viewModel.respondToRequest(request, true) }) { Text("Accept") }
                    }
                }
            }
            OutlinedTextField(name, { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(bio, { bio = it }, label = { Text("Bio") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Private profile")
                    Text("Only approved followers can see your profile.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.saved) Text("Profile saved.", color = MaterialTheme.colorScheme.primary)
            Button(enabled = !state.saving, onClick = { viewModel.save(name, username, bio, if (isPrivate) "private" else "public") }) {
                if (state.saving) CircularProgressIndicator()
                else Text("Save profile")
            }
        } ?: state.error?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
            androidx.compose.material3.TextButton(onClick = { viewModel.load(userId) }) { Text("Retry") }
        }
    }
}
