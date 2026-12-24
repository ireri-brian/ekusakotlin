package org.ekusa.ekusapp.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import org.ekusa.ekusapp.core.design.EkusBrandColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ekusa.ekusapp.core.media.ProfilePhotoCrop
import org.ekusa.ekusapp.core.media.RemoteImage

@Composable
fun ProfileEditorScreen(userId: String, settings: Boolean = false, collapsed: Boolean = false, viewModel: ProfileEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var savingEdits by remember { mutableStateOf(false) }
    var name by remember(state.profile?.id) { mutableStateOf(state.profile?.fullName.orEmpty()) }
    var username by remember(state.profile?.id) { mutableStateOf(state.profile?.username.orEmpty()) }
    var bio by remember(state.profile?.id) { mutableStateOf(state.profile?.bio.orEmpty()) }
    var isPrivate by remember(state.profile?.id) { mutableStateOf(state.profile?.visibility == "private") }
    LaunchedEffect(userId) { viewModel.load(userId) }
    org.ekusa.ekusapp.core.network.RefreshOnReconnect { viewModel.load(userId, force = true) }
    LaunchedEffect(state.saved, state.saving, state.error) {
        if (savingEdits && !state.saving) {
            if (state.saved) editing = false
            savingEdits = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (state.cached) Text("Showing saved profile", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.loading) org.ekusa.ekusapp.core.design.CommunitySkeleton()
        state.profile?.let { profile ->
            if (settings) {
                Text("Privacy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Private account", style = MaterialTheme.typography.titleMedium)
                        Text("Only approved followers can see private posts.", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
                Button(enabled = !state.saving, onClick = { viewModel.save(profile.fullName, profile.username, profile.bio, if (isPrivate) "private" else "public") }) { Text("Save settings") }
            } else if (editing) {
                Text("Edit profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                profile.avatarObjectKey?.let { RemoteImage(it, Modifier.size(88.dp).clip(CircleShape), "Current profile photo") }
                ProfilePhotoCrop { uri -> if (!state.saving) viewModel.updatePhoto(uri) }
                Text("Choose a square crop for your profile photo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(name, { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bio, { bio = it.take(500) }, label = { Text("Bio") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Button(enabled = !state.saving, onClick = { savingEdits = true; viewModel.save(name, username, bio, profile.visibility) }, modifier = Modifier.fillMaxWidth()) { Text("Save profile") }
                TextButton(onClick = { editing = false }) { Text("Done") }
            } else {
                val headerTint = org.ekusa.ekusapp.core.design.PhotoTint(profile.avatarObjectKey, MaterialTheme.colorScheme.primary)
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(if (collapsed) 32.dp else 88.dp).clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(headerTint,
                            MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary))),
                        contentAlignment = Alignment.CenterEnd) {
                        Text("EKUSA", Modifier.padding(end = 16.dp), color = androidx.compose.ui.graphics.Color.White.copy(alpha = .8f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier.size(116.dp).clip(CircleShape)
                            .background(Brush.sweepGradient(EkusBrandColors.loginGradient)).padding(4.dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(profile.fullName.firstOrNull()?.uppercase() ?: "E", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        profile.avatarObjectKey?.let { RemoteImage(it, Modifier.fillMaxSize().clip(CircleShape), "Your profile photo", ContentScale.Crop) }
                    }
                    Text(profile.fullName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("@${profile.username}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    if (profile.bio.isNotBlank()) Text(profile.bio, style = MaterialTheme.typography.bodyLarge)
                    Text("${profile.courseDepartment} · Year ${profile.studyYear}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.stats?.let { stats ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(stats.posts to "Posts", stats.followers to "Followers", stats.following to "Following").forEach { (count, label) ->
                            val animatedCount by androidx.compose.animation.core.animateIntAsState(count.toInt(), label = "Profile count")
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(animatedCount.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) { Text("Edit profile") }
                var selectedPost by remember { mutableStateOf<ProfilePost?>(null) }
                Text("Highlights", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (state.highlights.isEmpty()) Text("Open a post below to add it to highlights.", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.posts.filter { it.id in state.highlights }.forEach { post ->
                        Box(Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable { selectedPost = post }, contentAlignment = Alignment.Center) {
                            val image = state.postImages[post.id]
                            if (image != null) RemoteImage(image, Modifier.fillMaxSize(), "Highlight photo", ContentScale.Crop) else Text(post.body.take(18), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text("Your posts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${state.posts.size} recent posts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.posts.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        row.forEach { post ->
                            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer).clickable { selectedPost = post }, contentAlignment = Alignment.Center) {
                                val image = state.postImages[post.id]
                                if (image != null) RemoteImage(image, Modifier.fillMaxSize(), "Post photo", ContentScale.Crop, showStatus = true)
                                else Text(post.body, Modifier.padding(8.dp), maxLines = 5, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                selectedPost?.let { post ->
                    androidx.compose.ui.window.Dialog(onDismissRequest = { selectedPost = null },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = { selectedPost = null }) { Text("Back to profile") }
                            Text("Your post", style = MaterialTheme.typography.headlineSmall)
                            val index = state.posts.indexOfFirst { it.id == post.id }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(enabled = index > 0, onClick = { selectedPost = state.posts[index - 1] }) { Text("Previous") }
                                Text("${index + 1} / ${state.posts.size}", Modifier.padding(12.dp))
                                TextButton(enabled = index >= 0 && index < state.posts.lastIndex,
                                    onClick = { selectedPost = state.posts[index + 1] }) { Text("Next") }
                            }
                            state.postImages[post.id]?.let { image ->
                                var zoomed by remember { mutableStateOf(false) }
                                Box(Modifier.fillMaxWidth().weight(1f).clickable { zoomed = true }) {
                                    RemoteImage(image, Modifier.fillMaxSize(), "Post photo", showStatus = true)
                                }
                                if (zoomed) org.ekusa.ekusapp.core.design.ImmersiveGallery(listOf(image)) { zoomed = false }
                            }
                            Text(post.body, Modifier.weight(1f, fill = false))
                            Button(onClick = { viewModel.toggleHighlight(post.id); selectedPost = null }) {
                                Text(if (post.id in state.highlights) "Remove highlight" else "Add highlight")
                            }
                        }
                    }
                }
                if (state.followRequests.isNotEmpty()) {
                    Text("Follow requests", style = MaterialTheme.typography.titleLarge)
                    state.followRequests.forEach { request ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(request.fullName); Text("@${request.username}", style = MaterialTheme.typography.bodySmall) }
                            TextButton(onClick = { viewModel.respondToRequest(request, false) }) { Text("Decline") }
                            TextButton(onClick = { viewModel.respondToRequest(request, true) }) { Text("Accept") }
                        }
                    }
                }
            }
        }
        if (state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error); TextButton(onClick = { viewModel.load(userId) }) { Text("Retry") } }
        if (state.saved) Text("Profile saved.", color = MaterialTheme.colorScheme.primary)
    }
}
