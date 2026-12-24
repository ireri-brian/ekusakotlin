package org.ekusa.ekusapp.feature.messaging

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ekusa.ekusapp.core.media.ImagePickerButton
import org.ekusa.ekusapp.core.media.MemberAvatar
import org.ekusa.ekusapp.core.media.RemoteImage
import kotlinx.coroutines.delay

@Composable
fun MessagingScreen(viewModel: MessagingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active = state.activeConversationId
    if (active == null) Inbox(state, viewModel)
    else {
        val conversation = state.conversations.firstOrNull { it.id == active }
        Conversation(state, conversation, viewModel)
    }
}

@Composable
private fun Inbox(state: MessagingState, viewModel: MessagingViewModel) {
    var search by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    var members by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Messages", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Chat options") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("New message") }, onClick = { menu = false; dialog = "direct" })
                    DropdownMenuItem(text = { Text("New group") }, onClick = { menu = false; dialog = "group" })
                    DropdownMenuItem(text = { Text("Refresh") }, onClick = { menu = false; viewModel.refreshInbox() })
                }
            }
        }
        OutlinedTextField(search, { search = it }, label = { Text("Search conversations") }, singleLine = true,
            shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { dialog = "direct" }) { Text("New message") }
            OutlinedButton(onClick = { dialog = "group" }) { Text("New group") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        val filtered = state.conversations.filter { (it.title.orEmpty() + " " + it.otherName).contains(search, ignoreCase = true) }
        if (!state.loading && filtered.isEmpty()) Text("No conversations found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn {
            items(filtered, key = { it.id }) { item ->
                val name = if (item.kind == "group") item.title ?: "Group" else item.otherName.ifBlank { "Member" }
                Row(Modifier.fillMaxWidth().clickable { viewModel.openConversation(item.id) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (item.otherMemberId != null) MemberAvatar(item.otherMemberId, name) else InitialAvatar(name)
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(item.latestBody?.ifBlank { "Photo or message" } ?: "No messages yet",
                            maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (item.unreadCount > 0) Badge { Text(item.unreadCount.toString()) }
                }
                HorizontalDivider()
            }
        }
    }
    dialog?.let { kind ->
        AlertDialog(onDismissRequest = { dialog = null }, title = { Text(if (kind == "direct") "New message" else "Create group") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (kind == "direct") OutlinedTextField(username, { username = it }, label = { Text("Member username") })
                else {
                    OutlinedTextField(groupName, { groupName = it }, label = { Text("Group name") })
                    OutlinedTextField(members, { members = it }, label = { Text("Usernames, comma separated") })
                }
            } },
            confirmButton = { TextButton(onClick = {
                if (kind == "direct") viewModel.startDirect(username) else viewModel.createGroup(groupName, members)
                dialog = null
            }, enabled = if (kind == "direct") username.isNotBlank() else groupName.isNotBlank()) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } })
    }
}

@Composable
private fun InitialAvatar(name: String) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull()?.uppercase() ?: "E", color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun Conversation(state: MessagingState, item: ConversationSummary?, viewModel: MessagingViewModel) {
    val name = if (item?.kind == "group") item.title ?: "Group" else item?.otherName.orEmpty().ifBlank { "Conversation" }
    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var reply by remember { mutableStateOf<ConversationMessage?>(null) }
    var lifetime by remember { mutableStateOf<Int?>(null) }
    var once by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var timerMenu by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(state.messages.lastOrNull()?.id) {
        if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.lastIndex)
    }
    LaunchedEffect(state.info) { if (state.info == "Photo sent.") photo = null }
    LaunchedEffect(state.activeConversationId) {
        while (true) {
            delay(60_000)
            state.activeConversationId?.let(viewModel::refreshMessages)
        }
    }
    DisposableEffect(Unit) { onDispose { viewModel.closeOnce() } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = viewModel::closeConversation) { Icon(Icons.Outlined.ArrowBack, "Back to inbox") }
            if (item?.otherMemberId != null) MemberAvatar(item.otherMemberId, name) else InitialAvatar(name)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(if (state.typingMemberIds.isNotEmpty()) "Typing…" else if (item?.kind == "group") "${state.members.size} members" else "Direct chat",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { options = true }) { Icon(Icons.Outlined.MoreVert, "Conversation options") }
                DropdownMenu(options, { options = false }) {
                    DropdownMenuItem(text = { Text("Refresh chat") }, onClick = { options = false; state.activeConversationId?.let(viewModel::openConversation) })
                    DropdownMenuItem(text = { Text("Message timer") }, onClick = { options = false; timerMenu = true })
                }
            }
        }
        HorizontalDivider()
        if (lifetime != null) Text("Your new messages disappear after ${timerLabel(lifetime)}", Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        if (state.loadingMessages && state.messages.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
            state = list, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.messages, key = { it.id }) { message ->
                val privacy = state.privacy[message.id]
                ChatBubble(message, state.imageLinks[message.id], privacy, message.senderId == viewModel.currentUserId(),
                    onOpen = { viewModel.openOnce(message.id) }, onReply = { reply = message },
                    onReact = { viewModel.react(message) }, onDelete = { viewModel.deleteMessage(message) })
            }
        }
        state.error?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error) }
        reply?.let {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Reply to ${it.senderName}: ${it.body.take(60)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { reply = null }) { Text("Cancel") }
            }
        }
        if (photo != null) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                ImagePickerButton(photo, { photo = it }, !state.sending)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = once, onCheckedChange = { once = it })
                    Text("View once")
                    Spacer(Modifier.weight(1f))
                    Button(enabled = !state.sending, onClick = { photo?.let { viewModel.sendPhoto(it, reply?.id, lifetime, once) }; reply = null; once = false }) { Text("Send photo") }
                }
            }
        } else ImagePickerButton(null, { photo = it }, !state.sending)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it.take(6000); viewModel.updateTyping(it.isNotBlank()) },
                label = { Text("Message") }, shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f), maxLines = 4)
            FilledIconButton(enabled = text.isNotBlank() && !state.sending, onClick = {
                viewModel.sendMessage(text, reply?.id, lifetime); text = ""; reply = null; viewModel.updateTyping(false)
            }) { Icon(Icons.Outlined.Send, "Send") }
        }
    }
    if (timerMenu) AlertDialog(onDismissRequest = { timerMenu = false }, title = { Text("Disappearing messages") },
        text = { Column {
            listOf<Int?>(null, 86400, 604800, 7776000).forEach { duration ->
                TextButton(onClick = { lifetime = duration; timerMenu = false }) { Text(timerLabel(duration)) }
            }
        } }, confirmButton = { TextButton(onClick = { timerMenu = false }) { Text("Cancel") } })
    state.openedPhoto?.let { photoBitmap ->
        AlertDialog(onDismissRequest = viewModel::closeOnce,
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("View once") },
            text = { Image(photoBitmap.asImageBitmap(), "One time photo", Modifier.fillMaxWidth().heightIn(max = 420.dp)) },
            confirmButton = { TextButton(onClick = viewModel::closeOnce) { Text("Close photo") } })
    }
}

private fun timerLabel(seconds: Int?): String = when (seconds) {
    86400 -> "24 hours"
    604800 -> "7 days"
    7776000 -> "90 days"
    else -> "Off"
}

@Composable
private fun ChatBubble(message: ConversationMessage, imageKey: String?, privacy: MessagePrivacy?, mine: Boolean,
    onOpen: () -> Unit, onReply: () -> Unit, onReact: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Card(Modifier.widthIn(max = 310.dp), shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!mine) Text(message.senderName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (message.deletedAt != null) Text("Message deleted", style = MaterialTheme.typography.bodySmall)
                else if (privacy?.viewOnce == true) {
                    TextButton(enabled = !mine && !privacy.opened, onClick = onOpen) {
                        Text(if (mine) "View once photo sent" else if (privacy.opened) "Photo opened" else "◉ Open photo once")
                    }
                } else if (message.kind == "photo") {
                    if (imageKey != null) RemoteImage(imageKey, Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(12.dp)))
                    else Text("Photo unavailable")
                } else Text(message.body, style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (privacy?.expiresAt != null) Text("Timer · ", style = MaterialTheme.typography.labelSmall)
                    Text(message.sentAt.take(16).replace('T', ' '), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box {
                        TextButton(onClick = { menu = true }, contentPadding = PaddingValues(0.dp)) { Text("•••") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Reply") }, onClick = { menu = false; onReply() })
                            if (message.deletedAt == null) DropdownMenuItem(text = { Text("React") }, onClick = { menu = false; onReact() })
                            if (mine && message.deletedAt == null) DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                        }
                    }
                }
            }
        }
    }
}
