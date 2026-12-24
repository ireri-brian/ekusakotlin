package org.ekusa.ekusapp.feature.announcements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import org.ekusa.ekusapp.core.media.ImagePickerButton
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.design.CommunitySkeleton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import org.ekusa.ekusapp.core.design.EkusBrandColors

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
    val visibleAnnouncements = if (managementMode) state.announcements else state.announcements.filter { it.publishedAt != null }

    LaunchedEffect(state.info) {
        if (state.info == "Announcement submitted.") {
            title = ""; body = ""; scheduled = ""; eventTime = ""; eventLocation = ""; photo = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(if (managementMode) "Manage announcements" else "EKUSA announcements", style = MaterialTheme.typography.headlineSmall)
                Text(if (managementMode) "Publish and manage official notices" else "Official notices and association updates", style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (managementMode) TextButton(onClick = onBack) { Text("Back") }
                else TextButton(onClick = onOpenNotifications) { Text("Notifications") }
                TextButton(onClick = viewModel::refresh) { Text("Refresh") }
            }
        }
        if (state.cached) Text("Showing saved announcements", color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (managementMode && state.permissions.canPublish) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Publish announcement", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(title, { title = it.take(150) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it.take(12000) }, label = { Text("Announcement") }, minLines = 3, maxLines = 7, modifier = Modifier.fillMaxWidth())
                    ImagePickerButton(photo, { photo = it }, enabled = !state.saving)
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    categories.chunked(3).forEach { row ->
                        Row {
                            row.forEach { category ->
                                TextButton(onClick = { selectedCategory = category }) {
                                    Text(if (category == selectedCategory) "✓ ${categoryLabel(category)}" else categoryLabel(category))
                                }
                            }
                        }
                    }
                    OutlinedTextField(scheduled, { scheduled = it }, label = { Text("Schedule UTC (optional)") }, placeholder = { Text("2026-12-25T09:00:00Z") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(eventTime, { eventTime = it }, label = { Text("Event starts UTC (optional)") }, placeholder = { Text("2026-12-25T09:00:00Z") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(eventLocation, { eventLocation = it }, label = { Text("Event location (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !state.saving && title.isNotBlank() && body.isNotBlank(), onClick = {
                        viewModel.publish(title, body, selectedCategory, scheduled, eventTime, eventLocation, photo)
                    }) {
                        if (state.saving) CircularProgressIndicator() else Text("Publish or schedule")
                    }
                }
            }
        }

        if (state.loading && visibleAnnouncements.isEmpty()) CommunitySkeleton()
        if (!state.loading && visibleAnnouncements.isEmpty()) Text("No announcements yet.", modifier = Modifier.padding(vertical = 16.dp))
        visibleAnnouncements.forEach { announcement ->
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth().heightIn(min = 4.dp, max = 4.dp)
                            .clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(EkusBrandColors.loginGradient))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(categoryLabel(announcement.category), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        if (announcement.pinnedAt != null) Text("Pinned", style = MaterialTheme.typography.labelMedium)
                        if (announcement.scheduledFor != null && announcement.publishedAt == null) Text("Scheduled", style = MaterialTheme.typography.labelMedium)
                    }
                    Text(announcement.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (announcement.publishedAt != null) Text(announcement.publishedAt.take(10), style = MaterialTheme.typography.bodySmall)
                    Text(announcement.body.take(260) + if (announcement.body.length > 260) "…" else "", style = MaterialTheme.typography.bodyMedium)
                    state.imageLinks[announcement.id]?.let { RemoteImage(it, Modifier.fillMaxWidth().heightIn(max = 320.dp), publicCache = announcement.publishedAt != null) }
                    announcement.eventStartsAt?.let { Text("Event: ${it.take(16)}${announcement.eventLocation?.let { location -> " · $location" }.orEmpty()}", style = MaterialTheme.typography.bodySmall) }
                    Row {
                        TextButton(onClick = { viewModel.markRead(announcement); viewModel.loadComments(announcement); commentTarget = announcement; commentBody = "" }) {
                            Text("${announcement.commentCount} comments${if (announcement.viewerHasRead) " · Read" else ""}")
                        }
                        if (managementMode && state.permissions.canPin && announcement.publishedAt != null) TextButton(onClick = { viewModel.togglePinned(announcement) }) { Text(if (announcement.pinnedAt == null) "Pin" else "Unpin") }
                        if (managementMode && state.permissions.canReadership && announcement.publishedAt != null) TextButton(onClick = { readerTarget = announcement; viewModel.loadReaders(announcement) }) { Text("Readership") }
                    }
                }
            }
        }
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
