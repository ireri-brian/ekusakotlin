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
import org.ekusa.ekusapp.core.design.EkusDesign
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ekusa.ekusapp.core.media.ProfilePhotoCrop
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.media.ImagePickerButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileEditorScreen(userId: String, settings: Boolean = false, collapsed: Boolean = false, viewModel: ProfileEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
        if (state.loading && state.profile == null) ProfileLoadingSkeleton()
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
                Text("Make it yours", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Update how you appear to the EKUSA community.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Profile cover", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(EkusBrandColors.loginGradient))) {
                            profile.coverObjectKey?.let { RemoteImage(it, Modifier.fillMaxSize(), "Profile cover preview", ContentScale.Crop) }
                            Box(Modifier.align(Alignment.BottomStart).padding(12.dp).size(52.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface).padding(3.dp).clip(CircleShape)) {
                                if (profile.avatarObjectKey != null) RemoteImage(profile.avatarObjectKey, Modifier.fillMaxSize().clip(CircleShape), "Avatar on cover", ContentScale.Crop)
                                else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                    Text(name.firstOrNull()?.uppercase() ?: "E", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        ImagePickerButton(null, onSelected = { uri -> if (uri != null && !state.saving) viewModel.updateCoverPhoto(uri) }, enabled = !state.saving)
                        Text("A landscape photo works best. Your avatar will sit over the cover.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Profile photo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(76.dp).clip(CircleShape).background(Brush.sweepGradient(EkusBrandColors.loginGradient)).padding(3.dp).clip(CircleShape)) {
                                profile.avatarObjectKey?.let { RemoteImage(it, Modifier.fillMaxSize().clip(CircleShape), "Current profile photo", ContentScale.Crop) }
                            }
                            Column(Modifier.weight(1f)) {
                                ProfilePhotoCrop { uri -> if (!state.saving) viewModel.updatePhoto(uri) }
                                Text("Square crop", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("About you", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(name, { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                        OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                        OutlinedTextField(bio, { bio = it.take(500) }, label = { Text("Bio") }, placeholder = { Text("A little about you…") }, minLines = 3, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                        Text("${bio.length} / 500", Modifier.align(Alignment.End), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(enabled = !state.saving, onClick = { savingEdits = true; viewModel.save(name, username, bio, profile.visibility) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(18.dp)) {
                    Text(if (state.saving) "Saving profile…" else "Save profile")
                }
                TextButton(onClick = { editing = false }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel") }
            } else {
                val headerTint = org.ekusa.ekusapp.core.design.PhotoTint(profile.avatarObjectKey, MaterialTheme.colorScheme.primary)
                var avatarExpanded by remember(profile.avatarObjectKey) { mutableStateOf(false) }
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(if (collapsed) 64.dp else 210.dp)) {
                        Box(Modifier.fillMaxWidth().height(if (collapsed) 32.dp else 150.dp).align(Alignment.TopCenter)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.horizontalGradient(listOf(headerTint, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary))),
                            contentAlignment = Alignment.CenterEnd) {
                            profile.coverObjectKey?.let { RemoteImage(it, Modifier.fillMaxSize(), "Profile cover photo", ContentScale.Crop) }
                            Text("EKUSA", Modifier.padding(end = 16.dp), color = androidx.compose.ui.graphics.Color.White.copy(alpha = .8f),
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        if (!collapsed) Box(
                            Modifier.align(Alignment.BottomCenter).size(116.dp).clip(CircleShape)
                                .background(Brush.sweepGradient(EkusBrandColors.loginGradient)).padding(4.dp)
                                .clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable { avatarExpanded = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(profile.fullName.firstOrNull()?.uppercase() ?: "E", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            profile.avatarObjectKey?.let { RemoteImage(it, Modifier.fillMaxSize().clip(CircleShape), "Your profile photo", ContentScale.Crop) }
                        }
                    }
                    Text(profile.fullName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("@${profile.username}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    if (profile.bio.isNotBlank()) Text(profile.bio, style = MaterialTheme.typography.bodyLarge)
                    Text("${profile.courseDepartment} · Year ${profile.studyYear}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (avatarExpanded) androidx.compose.ui.window.Dialog(onDismissRequest = { avatarExpanded = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .94f)).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { avatarExpanded = false }) { Text("Close", color = androidx.compose.ui.graphics.Color.White) }
                        }
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                                Text(profile.fullName.firstOrNull()?.uppercase() ?: "E", style = MaterialTheme.typography.displayLarge)
                                profile.avatarObjectKey?.let { RemoteImage(it, Modifier.fillMaxSize(), "Expanded profile picture", ContentScale.Fit, showStatus = true) }
                            }
                        }
                        Button(onClick = { avatarExpanded = false; editing = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                            shape = RoundedCornerShape(18.dp)) { Text("Change profile picture") }
                    }
                }
                state.stats?.let { stats ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = EkusDesign.hairline(alpha = 0.7f),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            listOf(stats.posts to "Posts", stats.followers to "Followers", stats.following to "Following").forEach { (count, label) ->
                                val animatedCount by androidx.compose.animation.core.animateIntAsState(count.toInt(), label = "Profile count")
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(animatedCount.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { editing = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = EkusDesign.hairline(alpha = 0.9f),
                ) { Text("Edit profile", fontWeight = FontWeight.SemiBold) }
                var selectedPost by remember { mutableStateOf<ProfilePost?>(null) }
                var deleteTarget by remember { mutableStateOf<ProfilePost?>(null) }
                var savingImage by remember { mutableStateOf(false) }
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { post ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { selectedPost = post },
                                contentAlignment = Alignment.Center,
                            ) {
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
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { selectedPost = null }) { Text("‹ Profile") }
                                Spacer(Modifier.weight(1f))
                                Text("POST", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                var menu by remember(post.id) { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, "Post options") }
                                    DropdownMenu(menu, { menu = false }) {
                                        DropdownMenuItem(text = { Text("Save image to device") }, leadingIcon = { Icon(Icons.Outlined.Download, null) }, onClick = {
                                            menu = false
                                            val key = state.postImages[post.id] ?: return@DropdownMenuItem
                                            savingImage = true
                                            scope.launch {
                                                val saved = withContext(Dispatchers.IO) { runCatching {
                                                    val bitmap = org.ekusa.ekusapp.core.media.imageStore(context).bitmap(key) ?: error("Image unavailable")
                                                    val values = android.content.ContentValues().apply {
                                                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "EKUSA_${post.id}.jpg")
                                                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                                        if (android.os.Build.VERSION.SDK_INT >= 29) put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/EKUSA")
                                                    }
                                                    val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not save")
                                                    context.contentResolver.openOutputStream(uri)?.use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, it)) }
                                                }.isSuccess }
                                                savingImage = false
                                                android.widget.Toast.makeText(context, if (saved) "Saved to Pictures/EKUSA" else "Could not save image", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }, enabled = state.postImages[post.id] != null)
                                        DropdownMenuItem(text = { Text(if (post.visibility == "public") "Make followers only" else "Make public") },
                                            leadingIcon = { Icon(if (post.visibility == "public") Icons.Outlined.PeopleOutline else Icons.Outlined.Public, null) }, onClick = {
                                                menu = false; viewModel.changePostVisibility(post.id, if (post.visibility == "public") "followers" else "public")
                                            })
                                        DropdownMenuItem(text = { Text(if (post.id in state.highlights) "Remove highlight" else "Add to highlight") },
                                            leadingIcon = { Icon(if (post.id in state.highlights) Icons.Outlined.BookmarkRemove else Icons.Outlined.BookmarkAdd, null) }, onClick = {
                                                menu = false; viewModel.toggleHighlight(post.id)
                                            })
                                        DropdownMenuItem(text = { Text("Delete post", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deleteTarget = post })
                                    }
                                }
                            }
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
                            val postGlow = org.ekusa.ekusapp.core.design.PhotoTint(state.postImages[post.id], MaterialTheme.colorScheme.primary)
                            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(
                                    postGlow.copy(alpha = .24f), MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .48f),
                                ))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.size(4.dp, 30.dp).clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(EkusBrandColors.loginGradient)))
                                        Column {
                                            Text("A MOMENT FROM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                            Text("${profile.fullName}  ·  @${profile.username}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Text(post.body, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium,
                                        lineHeight = MaterialTheme.typography.titleLarge.lineHeight)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(if (post.visibility == "public") "PUBLIC" else "FOLLOWERS", style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (post.id in state.highlights) Text("·  HIGHLIGHTED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (savingImage) LinearProgressIndicator(Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
                deleteTarget?.let { target -> AlertDialog(onDismissRequest = { deleteTarget = null },
                    title = { Text("Delete this post?") }, text = { Text("This removes it from your profile and the community feed.") },
                    confirmButton = { TextButton(onClick = { viewModel.deletePost(target.id); deleteTarget = null; selectedPost = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
                    dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }) }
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

@Composable
private fun ProfileLoadingSkeleton() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.fillMaxWidth().height(138.dp), RoundedCornerShape(20.dp))
        org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.size(112.dp), CircleShape)
        org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.width(176.dp).height(28.dp))
        org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.width(112.dp).height(18.dp))
        org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.width(200.dp).height(18.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            repeat(3) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.width(38.dp).height(26.dp))
                    org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.width(62.dp).height(16.dp))
                }
            }
        }
        org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.fillMaxWidth().height(52.dp), RoundedCornerShape(18.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.width(118.dp).height(26.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.weight(1f).aspectRatio(1f), RoundedCornerShape(5.dp)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { org.ekusa.ekusapp.core.design.SkeletonBlock(Modifier.weight(1f).aspectRatio(1f), RoundedCornerShape(5.dp)) }
        }
    }
}
