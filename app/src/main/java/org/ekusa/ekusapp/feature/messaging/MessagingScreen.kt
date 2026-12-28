package org.ekusa.ekusapp.feature.messaging
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ekusa.ekusapp.core.media.MemberAvatar
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.feature.membership.MemberProfile
import org.ekusa.ekusapp.feature.status.prepareCameraPhoto
import java.io.File
import kotlin.math.roundToInt
@Composable
fun MessagingScreen(
    onChatOpenChanged: (Boolean) -> Unit = {},
    viewModel: MessagingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    org.ekusa.ekusapp.core.network.RefreshOnReconnect {
        viewModel.refreshInbox()
        state.activeConversationId?.let(viewModel::refreshMessages)
    }
    val active = state.activeConversationId
    LaunchedEffect(active) { onChatOpenChanged(active != null) }
    DisposableEffect(Unit) { onDispose { onChatOpenChanged(false) } }
    BackHandler(enabled = active != null) { viewModel.closeConversation() }
    if (active == null) Inbox(state, viewModel)
    else Conversation(state, state.conversations.firstOrNull { it.id == active }, viewModel)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Inbox(state: MessagingState, viewModel: MessagingViewModel) {
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var newMessage by rememberSaveable { mutableStateOf(false) }
    var groupDialog by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<ProfileTarget?>(null) }
    var noteTarget by remember { mutableStateOf<MessageNote?>(null) }
    var noteEditor by remember { mutableStateOf(false) }
    var noteDraft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) { delay(20_000); viewModel.refreshInbox(silent = true) }
    }
    Box(Modifier.fillMaxSize()) {
        val inboxList = rememberLazyListState()
        val collapsed = inboxList.firstVisibleItemIndex > 0
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Messages", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (!collapsed) Text(if (state.cached) "Saved conversations · offline or refreshing" else "Your conversations", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) search = "" }) {
                    Icon(Icons.Outlined.Search, "Search conversations", tint = MaterialTheme.colorScheme.primary)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Inbox options") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("New group") }, onClick = { menu = false; groupDialog = true })
                        DropdownMenuItem(text = { Text("Refresh") }, onClick = { menu = false; viewModel.refreshInbox() })
                    }
                }
            }
            if (searchOpen) {
                OutlinedTextField(search, { search = it }, singleLine = true, placeholder = { Text("Search conversations") },
                    shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
            if (!searchOpen) {
                val myId = viewModel.currentUserId()
                val myNote = state.notes.firstOrNull { it.authorId == myId }
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.width(68.dp).clickable { noteDraft = myNote?.body.orEmpty(); noteEditor = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            InitialAvatar("You")
                            Text("+", Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(if (myNote == null) "Your note" else myNote.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                    }
                    state.notes.filter { it.authorId != myId }.forEach { note ->
                        Column(Modifier.width(68.dp).clickable { noteTarget = note }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(org.ekusa.ekusapp.core.design.EkusBrandColors.loginGradient)).padding(2.dp)
                                .clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                                Text(note.fullName.firstOrNull()?.uppercase() ?: "E", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(note.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.loading && state.conversations.isEmpty()) org.ekusa.ekusapp.core.design.CommunitySkeleton()
            val filtered = state.conversations.filter {
                (it.title.orEmpty() + " " + it.otherName + " " + it.otherUsername).contains(search, ignoreCase = true)
            }
            if (!state.loading && filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    org.ekusa.ekusapp.core.design.CommunityEmptyState(
                        if (search.isBlank()) "Start a conversation" else "No conversations found",
                        if (search.isBlank()) "Find a member to say hello." else "Try another search.")
                }
            } else LazyColumn(state = inboxList, contentPadding = PaddingValues(bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { item ->
                    val name = if (item.kind == "group") item.title ?: "Group" else item.otherName.ifBlank { "Member" }
                    Surface(
                        onClick = { viewModel.openConversation(item.id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = org.ekusa.ekusapp.core.design.EkusDesign.hairline(alpha = 0.65f),
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(if (item.otherMemberId != null) Modifier.clickable {
                                profile = ProfileTarget(item.otherMemberId, name, item.otherUsername)
                            } else Modifier) {
                                if (item.otherMemberId != null) MemberAvatar(item.otherMemberId, name) else InitialAvatar(name)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    item.latestBody?.ifBlank { "Photo or message" } ?: "No messages yet",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (item.unreadCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (item.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (item.unreadCount > 0) Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) { Text(item.unreadCount.toString(), style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }
        FloatingActionButton(onClick = { newMessage = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape) {
            Icon(Icons.Outlined.Edit, "Start a message")
        }
    }
    if (noteEditor) AlertDialog(onDismissRequest = { noteEditor = false }, title = { Text("Your note") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(noteDraft, { noteDraft = it.take(60) }, label = { Text("Share a thought") }, supportingText = { Text("${noteDraft.length}/60 · disappears after 24 hours") }, singleLine = true)
            Text("Only people you’ve chatted with can see your note.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } },
        confirmButton = { TextButton(onClick = { viewModel.saveNote(noteDraft); noteEditor = false }) { Text("Save") } },
        dismissButton = { Row {
            if (state.notes.any { it.authorId == viewModel.currentUserId() }) TextButton(onClick = { viewModel.saveNote(""); noteEditor = false }) { Text("Remove") }
            TextButton(onClick = { noteEditor = false }) { Text("Cancel") }
        } })
    noteTarget?.let { note -> AlertDialog(onDismissRequest = { noteTarget = null },
        title = { Text(note.fullName) }, text = { Text(note.body, style = MaterialTheme.typography.titleMedium) },
        confirmButton = { TextButton(onClick = { noteTarget = null }) { Text("Close") } }) }
    if (newMessage) {
        var query by rememberSaveable { mutableStateOf("") }
        val searchFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { delay(250); searchFocus.requestFocus() }
        ModalBottomSheet(onDismissRequest = { newMessage = false; viewModel.searchPeople("") }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("New message", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(query, { query = it; viewModel.searchPeople(it) }, singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("Name or username") },
                    shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().focusRequester(searchFocus))
                if (state.peopleLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.peopleError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (query.trim().length < 2) Text("Search registered EKUSA members.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else if (!state.peopleLoading && state.people.isEmpty()) Text("No matching members.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.people, key = { it.id }) { member ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { viewModel.startDirectMember(member) }
                            .padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.clickable { profile = ProfileTarget(member.id, member.fullName, member.username) }) {
                                MemberAvatar(member.id, member.fullName)
                            }
                            Column {
                                Text(member.fullName, fontWeight = FontWeight.SemiBold)
                                Text("@" + member.username, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    if (groupDialog) GroupDialog(viewModel) { groupDialog = false }
    profile?.let { ProfileDialog(it, viewModel) { profile = null } }
}
@Composable
private fun GroupDialog(viewModel: MessagingViewModel, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var members by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close, title = { Text("Create group") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Group name") })
            OutlinedTextField(members, { members = it }, label = { Text("Usernames, comma separated") })
        } }, confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { viewModel.createGroup(name, members); close() }) { Text("Create") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
}
private data class ProfileTarget(val id: String, val name: String, val username: String)
@Composable
private fun ProfileDialog(target: ProfileTarget, viewModel: MessagingViewModel, close: () -> Unit) {
    var profile by remember(target.id) { mutableStateOf<MemberProfile?>(null) }
    var highlights by remember(target.id) { mutableStateOf(emptyList<org.ekusa.ekusapp.feature.profile.ProfilePost>() to emptyMap<String, String>()) }
    LaunchedEffect(target.id) { if (target.username.isNotBlank()) profile = viewModel.findProfile(target.id, target.username) }
    LaunchedEffect(target.id) { highlights = viewModel.publicHighlights(target.id) }
    AlertDialog(onDismissRequest = close,
        title = { Text("Member profile") },
        text = { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()) {
            MemberAvatar(target.id, target.name)
            Text(profile?.fullName ?: target.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (target.username.isNotBlank()) Text("@" + target.username, color = MaterialTheme.colorScheme.primary)
            profile?.let {
                Text(it.courseDepartment, style = MaterialTheme.typography.bodyMedium)
                if (it.studyYear > 0) Text("Year " + it.studyYear, style = MaterialTheme.typography.bodySmall)
                if (it.isVerified) Text("Verified member", color = MaterialTheme.colorScheme.primary)
            }
            if (highlights.first.isNotEmpty()) {
                Text("Highlights", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    highlights.first.take(10).forEach { post ->
                        Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center) {
                            val key = highlights.second[post.id]
                            if (key != null) RemoteImage(key, Modifier.fillMaxSize().clip(CircleShape))
                            else Text(post.body.take(10), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        } }, confirmButton = { TextButton(onClick = close) { Text("Close") } })
}
@Composable
private fun InitialAvatar(name: String) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull()?.uppercase() ?: "E", color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}
private data class ChatTone(val name: String, val color: Color)
private val chatTones = listOf(
    ChatTone("Ocean", Color(0xFF1764C5)), ChatTone("Violet", Color(0xFF6944BC)),
    ChatTone("Rose", Color(0xFFB83767)), ChatTone("Forest", Color(0xFF19765A)),
    ChatTone("Amber", Color(0xFF965613)),
)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Conversation(state: MessagingState, item: ConversationSummary?, viewModel: MessagingViewModel) {
    val conversationId = state.activeConversationId ?: return
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("chat_colors", Context.MODE_PRIVATE) }
    var toneName by remember(conversationId) { mutableStateOf(prefs.getString(conversationId, "Ocean") ?: "Ocean") }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tone = chatTones.firstOrNull { it.name == toneName } ?: chatTones.first()
    val photoGallery = remember(state.messages, state.imageLinks) { state.messages.mapNotNull { state.imageLinks[it.id] } }
    val name = if (item?.kind == "group") item.title ?: "Group" else item?.otherName.orEmpty().ifBlank { "Conversation" }
    var text by rememberSaveable(conversationId) { mutableStateOf("") }
    var photo by rememberSaveable(conversationId) { mutableStateOf<String?>(null) }
    var photoPreview by rememberSaveable(conversationId) { mutableStateOf(false) }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var reply by remember { mutableStateOf<ConversationMessage?>(null) }
    var lifetime by rememberSaveable(conversationId) { mutableStateOf<Int?>(null) }
    var once by rememberSaveable(conversationId) { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var timerMenu by remember { mutableStateOf(false) }
    var colorMenu by remember { mutableStateOf(false) }
    var mediaMenu by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<ProfileTarget?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var voiceActive by remember(conversationId, state.draftVersion) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var lastVersion by remember { mutableIntStateOf(state.draftVersion) }
    fun discardCamera(value: String?) {
        if (value == null) return
        val uri = Uri.parse(value)
        if (uri.authority == context.packageName + ".instant-files") runCatching { context.contentResolver.delete(uri, null, null) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val output = pendingCamera
        pendingCamera = null
        if (success && output != null) {
            preparing = true
            scope.launch {
                try {
                    val prepared = prepareCameraPhoto(context, Uri.parse(output))
                    discardCamera(photo)
                    photo = prepared.toString()
                    once = false
                } catch (_: Exception) {
                    mediaError = "Could not prepare the photo."
                } finally { discardCamera(output); preparing = false }
            }
        } else discardCamera(output)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { discardCamera(photo); photo = uri.toString(); once = false; mediaError = null; photoPreview = true }
    }
    LaunchedEffect(state.draftVersion) {
        if (lastVersion != state.draftVersion) {
            discardCamera(photo); text = ""; photo = null; reply = null; once = false; photoPreview = false
            lastVersion = state.draftVersion
            viewModel.updateTyping(false)
        }
    }
    LaunchedEffect(photo) { if (photo != null) photoPreview = true }
    LaunchedEffect(state.messages.lastOrNull()?.id) {
        if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.lastIndex)
    }
    LaunchedEffect(conversationId) {
        while (true) {
            delay(12_000)
            if (item?.kind == "direct") viewModel.refreshReceipts(conversationId)
            viewModel.refreshReactions(conversationId)
        }
    }
    LaunchedEffect(conversationId) {
        while (true) { delay(60_000); viewModel.refreshMessages(conversationId) }
    }
    DisposableEffect(Unit) { onDispose { viewModel.closeOnce(); viewModel.updateTyping(false) } }
    val me = viewModel.currentUserId()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = viewModel::closeConversation) { Icon(Icons.Outlined.ArrowBack, "Back to messages") }
            val memberId = item?.otherMemberId
            Box(if (memberId != null) Modifier.clickable { profile = ProfileTarget(memberId, name, item?.otherUsername.orEmpty()) } else Modifier) {
                if (memberId != null) MemberAvatar(memberId, name) else InitialAvatar(name)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (state.typingMemberIds.isNotEmpty()) TypingDots(tone.color)
                else Text(when {
                    item?.kind == "group" -> state.members.size.toString() + " members"
                    memberId != null && memberId in state.onlineMemberIds -> "Online"
                    else -> "Direct chat"
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { options = true }) { Icon(Icons.Outlined.MoreVert, "Chat options") }
                DropdownMenu(options, { options = false }) {
                    DropdownMenuItem(text = { Text("Chat color") }, leadingIcon = { Icon(Icons.Outlined.Palette, null) },
                        onClick = { options = false; colorMenu = true })
                    DropdownMenuItem(text = { Text("Message timer") }, onClick = { options = false; timerMenu = true })
                    DropdownMenuItem(text = { Text("Refresh chat") }, onClick = { options = false; viewModel.refreshMessages(conversationId) })
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(
            Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, tone.color.copy(alpha = 0.12f))))) {
            Canvas(Modifier.fillMaxSize()) {
                for (i in 0..17) {
                    val x = size.width * (((i * 37 + 11) % 100) / 100f)
                    val y = size.height * (((i * 53 + 7) % 100) / 100f)
                    drawCircle(tone.color.copy(alpha = 0.06f), radius = (3 + i % 5).dp.toPx(), center = androidx.compose.ui.geometry.Offset(x, y))
                }
            }
            if (state.loadingMessages && state.messages.isEmpty()) org.ekusa.ekusapp.core.design.ChatSkeleton()
            if (state.cachedMessages) Text("Saved messages · reconnect to refresh", Modifier.padding(8.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.messages, key = { _, message -> message.id }) { index, message ->
                    val day = message.sentAt.take(10)
                    if (index == 0 || state.messages[index - 1].sentAt.take(10) != day) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(day, Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    val quoted = message.replyTo?.let { id -> state.messages.firstOrNull { it.id == id } }
                    ChatBubble(message, quoted, state.imageLinks[message.id], state.privacy[message.id],
                        message.senderId == me, item?.kind == "group", tone, state.receipts[message.id] ?: "sent",
                        gallery = photoGallery, voiceKey = state.voiceLinks[message.id],
                        reactions = state.reactions[message.id].orEmpty(), loadVoice = viewModel::downloadVoice,
                        onOpen = { viewModel.openOnce(message.id) }, onReply = { reply = message },
                        onReact = { reaction -> viewModel.react(message, reaction) }, onDelete = { viewModel.deleteMessage(message) },
                        onRetryPhoto = { viewModel.refreshMessages(conversationId) })
                }
            }
        }
        state.error?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error) }
        if (lifetime != null) Text("New messages disappear after " + timerLabel(lifetime), Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.labelSmall, color = tone.color)
        reply?.let {
            Row(Modifier.fillMaxWidth().background(tone.color.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reply to " + it.senderName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(if (it.kind == "photo") "Photo" else it.body.take(80), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { reply = null }) { Text("Cancel") }
            }
        }
        photo?.let { selected ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(model = Uri.parse(selected), contentDescription = "Open full photo preview", contentScale = ContentScale.Fit,
                    modifier = Modifier.size(62.dp).clip(RoundedCornerShape(14.dp)).clickable { photoPreview = true })
                TextButton(onClick = { photoPreview = true }) { Text("Preview") }
                Checkbox(checked = once, onCheckedChange = { once = it }, enabled = !state.sending)
                Text("View once", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !state.sending, onClick = { discardCamera(photo); photo = null; once = false }) { Text("Remove") }
            }
        }
        mediaError?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box {
                IconButton(enabled = !state.sending && !preparing && !voiceActive, onClick = { mediaMenu = true },
                    modifier = Modifier.clip(CircleShape).background(tone.color.copy(alpha = 0.12f))) {
                    Icon(Icons.Outlined.CameraAlt, "Add photo", tint = tone.color)
                }
                if (mediaMenu) ModalBottomSheet(onDismissRequest = { mediaMenu = false }) {
                    Text("Attachments", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                    DropdownMenuItem(text = { Text("Take photo") }, leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) }, onClick = {
                        mediaMenu = false; mediaError = null
                        try {
                            val directory = File(context.cacheDir, "instant").apply { mkdirs() }
                            val file = File.createTempFile("chat_", ".jpg", directory)
                            val uri = FileProvider.getUriForFile(context, context.packageName + ".instant-files", file)
                            pendingCamera = uri.toString()
                            camera.launch(uri)
                        } catch (_: Exception) {
                            discardCamera(pendingCamera); pendingCamera = null; mediaError = "Could not open the camera."
                        }
                    })
                    DropdownMenuItem(text = { Text("Choose from gallery") }, leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) }, onClick = {
                        mediaMenu = false; mediaError = null
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                }
            }
            TextField(value = text, onValueChange = { text = it.take(6000); viewModel.updateTyping(it.isNotBlank()) },
                modifier = Modifier.weight(1f), enabled = !state.sending && !voiceActive, maxLines = 4,
                placeholder = { Text(if (photo != null) "Add a caption" else "Message") },
                shape = RoundedCornerShape(26.dp), colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent))
            key(conversationId, state.draftVersion) {
                VoiceComposer(enabled = !state.sending && !preparing && !voiceActive,
                    hasText = text.isNotBlank() || photo != null,
                    onSendText = {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    viewModel.sendDraft(text, photo?.let { Uri.parse(it) }, reply?.id, lifetime, once)
                    },
                    onActiveChanged = { voiceActive = it },
                    onSend = { file -> viewModel.sendVoice(file, reply?.id, lifetime) },
                )
            }
        }
    }
    if (photoPreview && photo != null) ChatPhotoPreview(
        local = photo?.let(Uri::parse), caption = text, onCaption = { text = it.take(6000) },
        once = once, onOnce = { once = it }, sending = state.sending, error = state.error,
        onSend = { photo?.let { viewModel.sendDraft(text, Uri.parse(it), reply?.id, lifetime, once) } },
        onClose = { photoPreview = false },
    )
    profile?.let { ProfileDialog(it, viewModel) { profile = null } }
    if (colorMenu) AlertDialog(onDismissRequest = { colorMenu = false }, title = { Text("Chat color") },
        text = { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            chatTones.forEach { choice ->
                Box(Modifier.size(40.dp).clip(CircleShape).background(choice.color).clickable {
                    toneName = choice.name; prefs.edit().putString(conversationId, choice.name).apply(); colorMenu = false
                }, contentAlignment = Alignment.Center) { if (toneName == choice.name) Text("âœ“", color = Color.White) }
            }
        } }, confirmButton = { TextButton(onClick = { colorMenu = false }) { Text("Close") } })
    if (timerMenu) AlertDialog(onDismissRequest = { timerMenu = false }, title = { Text("Disappearing messages") },
        text = { Column {
            listOf<Int?>(null, 86400, 604800, 7776000).forEach { duration ->
                TextButton(onClick = { lifetime = duration; timerMenu = false }) { Text(timerLabel(duration)) }
            }
        } }, confirmButton = { TextButton(onClick = { timerMenu = false }) { Text("Cancel") } })
    state.openedPhoto?.let { photoBitmap ->
        AlertDialog(onDismissRequest = viewModel::closeOnce, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: ConversationMessage,
    quoted: ConversationMessage?,
    imageKey: String?,
    privacy: MessagePrivacy?,
    mine: Boolean,
    group: Boolean,
    tone: ChatTone,
    receipt: String,
    gallery: List<String>,
    voiceKey: String?,
    reactions: List<ReactionRow>,
    loadVoice: suspend (String) -> File,
    onOpen: () -> Unit,
    onReply: () -> Unit,
    onReact: (String) -> Unit,
    onDelete: () -> Unit,
    onRetryPhoto: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var showPhoto by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val threshold = with(LocalDensity.current) { 60.dp.toPx() }
    val offset by animateFloatAsState(drag, animationSpec = androidx.compose.animation.core.tween(if (dragging || org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) 0 else 180), label = "Reply swipe")
    val latestReply by rememberUpdatedState(onReply)
    var entered by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(message.id) { entered = true }
    val appearance by animateFloatAsState(if (entered) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(if (org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) 0 else 180), label = "Message arrival")
    Row(Modifier.fillMaxWidth().graphicsLayer { alpha = appearance; translationY = (1f - appearance) * 8.dp.toPx() }, horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }.pointerInput(message.id) {
            detectHorizontalDragGestures(
                onDragStart = { dragging = true },
                onDragCancel = { dragging = false; drag = 0f },
                onDragEnd = {
                    if (drag >= threshold && message.deletedAt == null) latestReply()
                    dragging = false; drag = 0f
                },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    drag = (drag + amount).coerceIn(0f, threshold * 1.5f)
                },
            )
        }) {
            val bubbleShape = RoundedCornerShape(
                topStart = 20.dp, topEnd = 20.dp,
                bottomStart = if (mine) 20.dp else 5.dp,
                bottomEnd = if (mine) 5.dp else 20.dp,
            )
            Surface(
                modifier = Modifier.widthIn(max = 320.dp).combinedClickable(
                    onClick = {}, onLongClick = { menu = true },
                    onDoubleClick = { if (message.deletedAt == null) onReact("like") },
                ),
                shape = bubbleShape,
                color = if (mine) tone.color else MaterialTheme.colorScheme.surface,
                contentColor = if (mine) Color.White else MaterialTheme.colorScheme.onSurface,
                tonalElevation = if (mine) 0.dp else 1.dp,
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (!mine && group) Text(message.senderName, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    if (message.replyTo != null) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (mine) Color.White.copy(alpha = 0.17f) else tone.color.copy(alpha = 0.10f))
                            .padding(8.dp)) {
                            Text(quoted?.senderName ?: "Reply", style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold)
                            Text(when {
                                quoted == null || quoted.deletedAt != null -> "Original message unavailable"
                                quoted.kind == "photo" -> "Photo"
                                else -> quoted.body
                            }, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    when {
                        message.deletedAt != null -> Text("Message deleted", style = MaterialTheme.typography.bodySmall)
                        privacy?.viewOnce == true -> TextButton(enabled = !mine && !privacy.opened, onClick = onOpen,
                            colors = ButtonDefaults.textButtonColors(contentColor = if (mine) Color.White else tone.color)) {
                            Text(if (mine) "View once photo" else if (privacy.opened) "Photo opened" else "Open photo once")
                        }
                        message.kind == "voice" -> {
                            if (voiceKey != null) VoicePlayer(load = { loadVoice(voiceKey) })
                            else Text("Voice message unavailable")
                        }
                        message.kind == "photo" -> {
                            if (imageKey != null) ChatPhotoImage(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable { showPhoto = true }, key = imageKey)
                            else TextButton(onClick = onRetryPhoto) { Text("Photo unavailable Â· Retry") }
                            if (message.body.isNotBlank()) Text(message.body, style = MaterialTheme.typography.bodyLarge)
                        }
                        else -> Text(message.body, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (reactions.isNotEmpty()) Row(
                        Modifier.then(if (org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) Modifier else Modifier.animateContentSize()).clip(CircleShape).background(tone.color.copy(alpha = .18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        reactions.groupBy { it.reaction }.forEach { (reaction, entries) ->
                            AnimatedReaction(reaction, entries.size)
                        }
                    }
                    if (mine) {
                        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (receipt == "sent") Icons.Outlined.Done else Icons.Outlined.DoneAll,
                                contentDescription = when (receipt) { "read" -> "Read"; "delivered" -> "Delivered"; else -> "Sent" },
                                tint = if (receipt == "read") Color(0xFF89DEFF) else Color(0xFFD5D8DF),
                                modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (menu) androidx.compose.ui.window.Dialog(onDismissRequest = { menu = false }) {
                val view = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.SideEffect {
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                        window?.let { dialogWindow ->
                            dialogWindow.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                            val attributes = dialogWindow.attributes
                            attributes.blurBehindRadius = 24
                            dialogWindow.attributes = attributes
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (message.deletedAt == null) {
                            Text("React", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf("like", "love", "laugh", "sad", "wow").forEach { reaction ->
                                    TextButton(onClick = { menu = false; onReact(reaction) }) {
                                        Text(reactionEmoji(reaction), style = MaterialTheme.typography.titleLarge)
                                    }
                                }
                            }
                            TextButton(onClick = { menu = false; onReply() }) { Text("Reply") }
                        }
                        TextButton(onClick = { menu = false; details = true }) { Text("See more") }
                        if (mine && message.deletedAt == null) TextButton(onClick = { menu = false; onDelete() }) { Text("Delete") }
                        TextButton(onClick = { menu = false }) { Text("Close") }
                    }
                }
            }
        }
    }
    if (showPhoto && imageKey != null) ChatPhotoPreview(key = imageKey, gallery = gallery, onClose = { showPhoto = false })
    if (details) AlertDialog(onDismissRequest = { details = false }, title = { Text("Message details") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("From " + message.senderName)
            Text("Sent " + message.sentAt.replace('T', ' '))
            if (mine) Text("Status: " + receipt.replaceFirstChar { it.uppercase() })
            message.editedAt?.let { Text("Edited " + it.replace('T', ' ')) }
            privacy?.expiresAt?.let { Text("Expires " + it.replace('T', ' ')) }
            if (privacy?.viewOnce == true) Text("View once")
        } }, confirmButton = { TextButton(onClick = { details = false }) { Text("Close") } })
}
@Composable
private fun TypingDots(color: Color) {
    if (org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) {
        Text("Typing…", style = MaterialTheme.typography.bodySmall, color = color)
        return
    }
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "Typing")
    val phase by transition.animateFloat(0f, 3f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900,
            easing = androidx.compose.animation.core.LinearEasing)), label = "Typing dots")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Typing", style = MaterialTheme.typography.bodySmall, color = color)
        repeat(3) { index ->
            Box(Modifier.size(6.dp).background(color.copy(alpha = if (phase.toInt() == index) 1f else .3f), CircleShape))
        }
    }
}

private fun reactionEmoji(reaction: String): String = when (reaction) {
    "like" -> "👍"
    "love" -> "❤️"
    "laugh" -> "😂"
    "sad" -> "😢"
    "wow" -> "😮"
    else -> reaction
}

@Composable
private fun AnimatedReaction(reaction: String, count: Int) {
    val scale = remember(reaction) { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(reaction, count) {
        if (!org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) {
            scale.snapTo(.85f)
            scale.animateTo(1f, androidx.compose.animation.core.spring())
        }
    }
    Text(reactionEmoji(reaction) + " " + count,
        Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }, style = MaterialTheme.typography.labelMedium)
}
