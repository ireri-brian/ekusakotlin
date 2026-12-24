package org.ekusa.ekusapp.feature.messaging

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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import android.net.Uri
import org.ekusa.ekusapp.core.media.ImagePickerButton
import org.ekusa.ekusapp.core.media.RemoteImage
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MessagingScreen(viewModel: MessagingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active = state.activeConversationId
    if (active != null) {
        val conversation = state.conversations.firstOrNull { it.id == active }
        ConversationScreen(
            state = state,
            title = if (conversation?.kind == "group") conversation.title.orEmpty() else conversation?.otherName.orEmpty(),
            viewModel = viewModel,
        )
    } else {
        InboxScreen(state, viewModel)
    }
}

@Composable
private fun InboxScreen(state: MessagingState, viewModel: MessagingViewModel) {
    var username by remember { mutableStateOf("") }
    var groupTitle by remember { mutableStateOf("") }
    var groupMembers by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Messages", style = MaterialTheme.typography.headlineSmall)
                Text("Direct and group conversations", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = viewModel::refreshInbox) { Text("Refresh") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("New direct message", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(username, { username = it }, label = { Text("Member username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.startDirect(username) }, enabled = username.isNotBlank()) { Text("Start conversation") }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create a group", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(groupTitle, { groupTitle = it }, label = { Text("Group name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(groupMembers, { groupMembers = it }, label = { Text("Member usernames, comma separated") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.createGroup(groupTitle, groupMembers) }, enabled = groupTitle.isNotBlank()) { Text("Create group") }
            }
        }
        if (state.loading) CircularProgressIndicator()
        else if (state.conversations.isEmpty()) Text("Your conversations will appear here.")
        state.conversations.forEach { item ->
            TextButton(onClick = { viewModel.openConversation(item.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (item.kind == "group") item.title ?: "Group" else item.otherName.ifBlank { "Member" }, fontWeight = FontWeight.SemiBold)
                        if (item.unreadCount > 0) Text("${item.unreadCount} unread", color = MaterialTheme.colorScheme.primary)
                    }
                    Text(item.latestBody?.ifBlank { "Message deleted" } ?: "No messages yet", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun ConversationScreen(state: MessagingState, title: String, viewModel: MessagingViewModel) {
    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(state.info) { if (state.info == "Photo sent.") photo = null }
    var replyTo by remember { mutableStateOf<ConversationMessage?>(null) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(title.ifBlank { "Conversation" }, style = MaterialTheme.typography.titleLarge)
                Text("${state.members.size} members · ${state.onlineMemberIds.size} online", style = MaterialTheme.typography.bodySmall)
                state.typingMemberIds.takeIf { it.isNotEmpty() }?.let { typingIds ->
                    val names = typingIds.mapNotNull { id -> state.members.firstOrNull { it.memberId == id }?.fullName }
                    Text(names.firstOrNull()?.let { "$it is typing…" } ?: "Someone is typing…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Row {
                TextButton(onClick = { state.activeConversationId?.let(viewModel::openConversation) }) { Text("Refresh") }
                TextButton(onClick = viewModel::closeConversation) { Text("Inbox") }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        if (state.loadingMessages && state.messages.isEmpty()) CircularProgressIndicator()
        else Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.messages.forEach { message ->
                MessageRow(
                    message = message,
                    imageKey = state.imageLinks[message.id],
                    mine = message.senderId == viewModel.currentUserId(),
                    onReply = { replyTo = message },
                    onReact = { viewModel.react(message) },
                    onDelete = { viewModel.deleteMessage(message) },
                )
            }
        }
        state.error?.let {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { state.activeConversationId?.let(viewModel::openConversation) }) { Text("Retry") }
            }
        }
        replyTo?.let { Text("Replying to ${it.senderName}: ${it.body.take(80)}", style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(text, {
                text = it.take(6000)
                viewModel.updateTyping(it.isNotBlank())
            }, label = { Text("Message") }, modifier = Modifier.weight(1f), maxLines = 4)
            Button(enabled = text.isNotBlank() && !state.sending, onClick = {
                viewModel.sendMessage(text, replyTo?.id); text = ""; replyTo = null; viewModel.updateTyping(false)
            }) { Text("Send") }
        }
        ImagePickerButton(photo, { photo = it }, enabled = !state.sending)
        photo?.let { selected ->
            Button(enabled = !state.sending, onClick = { viewModel.sendPhoto(selected, replyTo?.id); replyTo = null }) { Text("Send photo") }
        }
    }
}

@Composable
private fun MessageRow(message: ConversationMessage, imageKey: String?, mine: Boolean, onReply: () -> Unit, onReact: () -> Unit, onDelete: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Card(modifier = Modifier.fillMaxWidth(if (mine) 0.88f else 1f)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!mine) Text(message.senderName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                if (message.deletedAt != null) Text("Message deleted", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Text(message.body, style = MaterialTheme.typography.bodyLarge)
                if (message.deletedAt == null) imageKey?.let { RemoteImage(it, Modifier.fillMaxWidth().heightIn(max = 300.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onReply) { Text("Reply") }
                    if (message.deletedAt == null) TextButton(onClick = onReact) { Text("React") }
                    if (mine && message.deletedAt == null) TextButton(onClick = onDelete) { Text("Delete") }
                    Text(message.sentAt.take(16).replace('T', ' '), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}
