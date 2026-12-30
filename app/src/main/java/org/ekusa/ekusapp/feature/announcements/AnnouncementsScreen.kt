package org.ekusa.ekusapp.feature.announcements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import org.ekusa.ekusapp.core.media.ImagePickerButton
import org.ekusa.ekusapp.core.media.FullScreenPhotoEditor
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.design.CommunitySkeleton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.core.design.EkusDesign

private val categories = listOf("general", "events", "important_notices", "welfare", "opportunities")

@Composable
fun AnnouncementsScreen(
    onOpenNotifications: () -> Unit,
    viewModel: AnnouncementViewModel = hiltViewModel(),
    managementMode: Boolean = false,
    onBack: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedCategory by remember { mutableStateOf("general") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var scheduled by remember { mutableStateOf("") }
    var eventTime by remember { mutableStateOf("") }
    var eventLocation by remember { mutableStateOf("") }
    var commentTarget by remember { mutableStateOf<Announcement?>(null) }
    var readerTarget by remember { mutableStateOf<Announcement?>(null) }
    var commentBody by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var editingCover by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Announcement?>(null) }
    val visibleAnnouncements = if (managementMode) state.announcements else state.announcements.filter { it.publishedAt != null && it.archivedAt == null }

    LaunchedEffect(state.info) {
        if (state.info == "Announcement submitted.") {
            title = ""; body = ""; scheduled = ""; eventTime = ""; eventLocation = ""; photo = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (managementMode) Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(EkusBrandColors.loginGradient)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (managementMode) "EKUSA · ADMIN DESK" else "EKUSA · COMMUNITY", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .82f), style = MaterialTheme.typography.labelLarge)
                    Row {
                        if (managementMode) TextButton(onClick = onBack) { Text("Back", color = androidx.compose.ui.graphics.Color.White) }
                        else TextButton(onClick = onOpenNotifications) { Text("Notifications", color = androidx.compose.ui.graphics.Color.White) }
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh announcements", tint = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
                Text(if (managementMode) "Announcements" else "Campus updates", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(if (managementMode) "Publish important news and keep members informed." else "Official notices and association updates, all in one place.", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodyMedium)
                if (managementMode) Text("${visibleAnnouncements.size} announcement${if (visibleAnnouncements.size == 1) "" else "s"}", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (state.cached) Text("Showing saved announcements", color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (managementMode && state.permissions.canPublish) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Create a post", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text("Share an update with EKUSA members.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(title, { title = it.take(150) }, label = { Text("Headline") }, placeholder = { Text("What should members know?") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(body, { body = it.take(12000) }, label = { Text("Details") }, placeholder = { Text("Add the important information here…") }, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${body.length} / 12000", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Category", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { category ->
                            FilterChip(selected = category == selectedCategory, onClick = { selectedCategory = category },
                                label = { Text(categoryLabel(category), style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Text("Cover image", style = MaterialTheme.typography.titleSmall)
                    photo?.let {
                        Box(Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 250.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            AsyncImage(model = it, contentDescription = "Announcement cover preview",
                                modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 250.dp), contentScale = ContentScale.Crop)
                            Text("COVER PREVIEW", Modifier.align(Alignment.BottomStart).padding(10.dp)
                                .clip(RoundedCornerShape(12.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .6f)).padding(horizontal = 10.dp, vertical = 5.dp),
                                color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(enabled = !state.saving, onClick = { editingCover = true }) {
                            Text(if (photo == null) "＋ Add cover image" else "Change cover image")
                        }
                        if (photo != null) TextButton(onClick = { photo = null }) { Text("Remove cover") }
                    }
                    Text("Optional details", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(scheduled, { scheduled = it }, label = { Text("Publish later (UTC)") }, placeholder = { Text("2026-12-25T09:00:00Z") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(eventTime, { eventTime = it }, label = { Text("Event start (UTC)") }, placeholder = { Text("2026-12-25T09:00:00Z") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(eventLocation, { eventLocation = it }, label = { Text("Event location") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                    Button(enabled = !state.saving && title.isNotBlank() && body.isNotBlank(), onClick = {
                        viewModel.publish(title, body, selectedCategory, scheduled, eventTime, eventLocation, photo)
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(18.dp)) {
                        if (state.saving) CircularProgressIndicator() else Text("Publish or schedule")
                    }
                }
            }
        }

        if (state.loading && visibleAnnouncements.isEmpty()) CommunitySkeleton()
        if (!state.loading && visibleAnnouncements.isEmpty()) Text("No announcements yet.", modifier = Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        visibleAnnouncements.forEach { announcement ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = EkusDesign.hairline(alpha = 0.65f),
                shadowElevation = 2.dp,
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val cover = state.imageLinks[announcement.id]
                    if (cover != null) {
                        RemoteImage(
                            cover,
                            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)),
                            "Announcement cover",
                            ContentScale.Crop,
                            publicCache = announcement.publishedAt != null,
                            showStatus = true,
                        )
                    } else Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(EkusBrandColors.loginGradient))
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            categoryLabel(announcement.category).uppercase(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                categoryLabel(announcement.category),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        if (announcement.pinnedAt != null) Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text("Pinned", color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.labelSmall)
                        }
                        if (announcement.archivedAt != null) Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text("Archived", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                        if (announcement.scheduledFor != null && announcement.publishedAt == null) Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.tertiaryContainer)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text("Scheduled", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    Text(announcement.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (announcement.publishedAt != null) Text(
                        announcement.publishedAt.take(10),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        announcement.body.take(260) + if (announcement.body.length > 260) "…" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    )
                    announcement.eventStartsAt?.let {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(
                                "Event: ${it.take(16)}${announcement.eventLocation?.let { location -> " · $location" }.orEmpty()}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { viewModel.markRead(announcement); viewModel.loadComments(announcement); commentTarget = announcement; commentBody = "" }) {
                            Text("${announcement.commentCount} comments${if (announcement.viewerHasRead) " · Read" else ""}")
                        }
                        if (managementMode && state.permissions.canPin && announcement.publishedAt != null) TextButton(onClick = { viewModel.togglePinned(announcement) }) { Text(if (announcement.pinnedAt == null) "Pin" else "Unpin") }
                        if (managementMode && state.permissions.canReadership && announcement.publishedAt != null) TextButton(onClick = { readerTarget = announcement; viewModel.loadReaders(announcement) }) { Text("Readership") }
                        if (managementMode && state.permissions.canPublish && announcement.publishedAt != null) TextButton(
                            onClick = { viewModel.setArchived(announcement, announcement.archivedAt == null) }) {
                            Text(if (announcement.archivedAt == null) "Archive" else "Restore")
                        }
                        if (managementMode && state.permissions.canPublish) TextButton(onClick = { deleting = announcement }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    if (editingCover) FullScreenPhotoEditor(photo, onDone = { photo = it; editingCover = false }, onClose = { editingCover = false })
    deleting?.let { item ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { deleting = null },
            title = { Text("Delete announcement?") }, text = { Text(item.title) },
            confirmButton = { TextButton(onClick = { viewModel.remove(item); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }

    commentTarget?.let { item ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { commentTarget = null },
            title = { Text(item.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.body)
                    state.comments.forEach { Text(it.body, style = MaterialTheme.typography.bodyMedium) }
                    OutlinedTextField(commentBody, { commentBody = it }, label = { Text("Add a comment") }, minLines = 2)
                }
            },
            confirmButton = { Button(enabled = commentBody.isNotBlank(), onClick = { viewModel.comment(item, commentBody); commentBody = "" }) { Text("Comment") } },
            dismissButton = { TextButton(onClick = { commentTarget = null }) { Text("Close") } },
        )
    }
    readerTarget?.let { item ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { readerTarget = null },
            title = { Text("Readership · ${item.title}") },
            text = { Column { if (state.readers.isEmpty()) Text("No views recorded yet.") else state.readers.forEach { Text("${it.fullName} · @${it.username}") } } },
            confirmButton = { TextButton(onClick = { readerTarget = null }) { Text("Close") } },
        )
    }
}

private fun categoryLabel(category: String): String = when (category) {
    "important_notices" -> "Important"
    else -> category.replace('_', ' ').replaceFirstChar(Char::uppercase)
}
