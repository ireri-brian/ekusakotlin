package org.ekusa.ekusapp.feature.messaging

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ekusa.ekusapp.core.design.ChatSkeleton
import org.ekusa.ekusapp.core.design.CommunityEmptyState
import org.ekusa.ekusapp.core.design.CommunitySkeleton
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.core.design.EkusDesign
import org.ekusa.ekusapp.core.design.ThemePreference
import org.ekusa.ekusapp.core.media.MemberAvatar
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.feature.membership.MemberProfile
import org.ekusa.ekusapp.feature.status.prepareCameraPhoto
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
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
    var mainTab by rememberSaveable { mutableIntStateOf(0) }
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
            Surface(Modifier.fillMaxWidth(), color = Color(0xFF075E54)) {
              Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("EKUSA", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    if (!collapsed) Text("Messages", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .78f))
                }
                IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) search = "" }) {
                    Icon(Icons.Outlined.Search, "Search conversations", tint = Color.White)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Inbox options", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("New group") }, onClick = { menu = false; groupDialog = true })
                        DropdownMenuItem(text = { Text("Refresh") }, onClick = { menu = false; viewModel.refreshInbox() })
                    }
                }
              }
            }
            androidx.compose.material3.TabRow(selectedTabIndex = mainTab, containerColor = Color(0xFF075E54),
                contentColor = Color.White) {
                listOf("CHATS", "STATUS", "CALLS").forEachIndexed { index, label ->
                    androidx.compose.material3.Tab(selected = mainTab == index, onClick = { mainTab = index; searchOpen = false },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) })
                }
            }
            if (searchOpen) {
                OutlinedTextField(
                    search, { search = it }, singleLine = true, placeholder = { Text("Search conversations") },
                    shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            if (!searchOpen && mainTab == 0) {
                val myId = viewModel.currentUserId()
                val myNote = state.notes.firstOrNull { it.authorId == myId }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        Modifier.width(68.dp).clickable { noteDraft = myNote?.body.orEmpty(); noteEditor = true },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            InitialAvatar("You")
                            Text(
                                "+",
                                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Text(
                            if (myNote == null) "Your note" else myNote.body,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    state.notes.filter { it.authorId != myId }.forEach { note ->
                        Column(
                            Modifier.width(68.dp).clickable { noteTarget = note },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(EkusBrandColors.loginGradient))
                                    .padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    note.fullName.firstOrNull()?.uppercase() ?: "E",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(note.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            if (mainTab == 1) {
                Text("Status", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                org.ekusa.ekusapp.feature.status.PhotoStatusStrip()
            } else if (mainTab == 2) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CommunityEmptyState("Calls aren’t available yet", "You can still start a conversation from the Chats tab.")
                }
            } else {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.loading && state.conversations.isEmpty()) CommunitySkeleton()
            val filtered = state.conversations.filter {
                (it.title.orEmpty() + " " + it.otherName + " " + it.otherUsername).contains(search, ignoreCase = true)
            }
            if (!state.loading && filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CommunityEmptyState(
                        if (search.isBlank()) "Start a conversation" else "No conversations found",
                        if (search.isBlank()) "Find a member to say hello." else "Try another search.",
                    )
                }
            } else LazyColumn(state = inboxList, contentPadding = PaddingValues(bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(filtered, key = { it.id }) { item ->
                    val name = if (item.kind == "group") item.title ?: "Group" else item.otherName.ifBlank { "Member" }
                    Column {
                      Row(
                            Modifier.fillMaxWidth().clickable { viewModel.openConversation(item.id) }.padding(horizontal = 8.dp, vertical = 12.dp),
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
                            Text(item.lastMessageAt?.let(::formatMessageTime).orEmpty(), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
                            if (item.unreadCount > 0) Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) { Text(item.unreadCount.toString(), style = MaterialTheme.typography.labelSmall) }
                        }
                      }
                      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .42f), modifier = Modifier.padding(start = 68.dp))
                    }
                }
            }
            }
        }
        FloatingActionButton(
            onClick = { newMessage = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
        ) {
            Icon(Icons.Outlined.Edit, "Start a message")
        }
    }
    if (noteEditor) AlertDialog(
        onDismissRequest = { noteEditor = false },
        title = { Text("Your note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    noteDraft, { noteDraft = it.take(60) },
                    label = { Text("Share a thought") },
                    supportingText = { Text("${noteDraft.length}/60 · disappears after 24 hours") },
                    singleLine = true,
                )
                Text("Only people you’ve chatted with can see your note.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.saveNote(noteDraft); noteEditor = false }) { Text("Save") } },
        dismissButton = {
            Row {
                if (state.notes.any { it.authorId == viewModel.currentUserId() }) TextButton(onClick = { viewModel.saveNote(""); noteEditor = false }) { Text("Remove") }
                TextButton(onClick = { noteEditor = false }) { Text("Cancel") }
            }
        },
    )
    noteTarget?.let { note ->
        AlertDialog(
            onDismissRequest = { noteTarget = null },
            title = { Text(note.fullName) },
            text = { Text(note.body, style = MaterialTheme.typography.titleMedium) },
            confirmButton = { TextButton(onClick = { noteTarget = null }) { Text("Close") } },
        )
    }
    if (newMessage) {
        var query by rememberSaveable { mutableStateOf("") }
        var searchEnabled by rememberSaveable { mutableStateOf(false) }
        val searchFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { viewModel.searchPeople("") }
        LaunchedEffect(searchEnabled) { if (searchEnabled) { delay(120); searchFocus.requestFocus() } }
        ModalBottomSheet(onDismissRequest = { newMessage = false; viewModel.searchPeople("") }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("New message", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Choose a registered member", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        searchEnabled = !searchEnabled
                        if (!searchEnabled) { query = ""; viewModel.searchPeople("") }
                    }) { Icon(Icons.Outlined.Search, contentDescription = "Search registered members") }
                }
                if (searchEnabled) OutlinedTextField(
                    query, { query = it; viewModel.searchPeople(it) }, singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("Name or username") },
                    shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                )
                if (state.peopleLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.peopleError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!state.peopleLoading && state.people.isEmpty()) Text(if (searchEnabled) "No matching members." else "No registered members found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.people, key = { it.id }) { member ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { viewModel.startDirectMember(member) }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.clickable { profile = ProfileTarget(member.id, member.fullName, member.username) }) {
                                MemberAvatar(member.id, member.fullName)
                            }
                            Column {
                                Text(member.fullName, fontWeight = FontWeight.SemiBold)
                                Text("@" + member.username, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Create group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Group name") })
                OutlinedTextField(members, { members = it }, label = { Text("Usernames, comma separated") })
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { viewModel.createGroup(name, members); close() }) { Text("Create") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

private data class ProfileTarget(val id: String, val name: String, val username: String)

@Composable
private fun ProfileDialog(target: ProfileTarget, viewModel: MessagingViewModel, close: () -> Unit) {
    var profile by remember(target.id) { mutableStateOf<MemberProfile?>(null) }
    var highlights by remember(target.id) { mutableStateOf(emptyList<org.ekusa.ekusapp.feature.profile.ProfilePost>() to emptyMap<String, String>()) }
    LaunchedEffect(target.id) { if (target.username.isNotBlank()) profile = viewModel.findProfile(target.id, target.username) }
    LaunchedEffect(target.id) { highlights = viewModel.publicHighlights(target.id) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Member profile") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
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
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        highlights.first.take(10).forEach { post ->
                            Box(
                                Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                val key = highlights.second[post.id]
                                if (key != null) RemoteImage(key, Modifier.fillMaxSize().clip(CircleShape))
                                else Text(post.body.take(10), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } },
    )
}

@Composable
private fun InitialAvatar(name: String) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.firstOrNull()?.uppercase() ?: "E", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
    }
}

private data class ChatTone(val name: String, val color: Color, val accent: Color)

private val chatTones = listOf(
    ChatTone("Emerald", Color(0xFF144D37), Color(0xFF00A884)),
    ChatTone("Ocean", Color(0xFF134B7A), Color(0xFF38BDF8)),
    ChatTone("Violet", Color(0xFF4B328A), Color(0xFFA78BFA)),
    ChatTone("Rose", Color(0xFF7B2447), Color(0xFFF472B6)),
    ChatTone("Amber", Color(0xFF6B3E10), Color(0xFFFBBF24)),
)

private val replyAccents = listOf(
    Color(0xFFF472B6), // Pink (matches screenshot)
    Color(0xFF38BDF8), // Cyan (matches screenshot)
    Color(0xFF34D399), // Emerald
    Color(0xFFFBBF24), // Amber
    Color(0xFFA78BFA), // Violet
)

private fun senderAccent(name: String): Color =
    replyAccents[abs(name.hashCode()) % replyAccents.size]

private fun formatMessageTime(iso: String): String {
    return runCatching {
        Instant.parse(iso).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrElse {
        if (iso.length >= 16) iso.substring(11, 16) else iso.take(5)
    }
}

private fun formatDayChip(datePrefix: String): String {
    return runCatching {
        val date = LocalDate.parse(datePrefix)
        val today = LocalDate.now()
        when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
        }
    }.getOrElse { datePrefix }
}

private val ReadTickCyan = Color(0xFF53BDEB)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Conversation(state: MessagingState, item: ConversationSummary?, viewModel: MessagingViewModel) {
    val conversationId = state.activeConversationId ?: return
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("chat_colors", Context.MODE_PRIVATE) }
    val stylePrefs = remember(context) { context.getSharedPreferences("chat_bubble_styles", Context.MODE_PRIVATE) }
    var toneName by remember(conversationId) { mutableStateOf(prefs.getString(conversationId, "Emerald") ?: "Emerald") }
    var bubbleStyle by remember(conversationId) { mutableStateOf(stylePrefs.getString(conversationId, "Classic") ?: "Classic") }
    val haptics = LocalHapticFeedback.current
    val tone = chatTones.firstOrNull { it.name == toneName } ?: chatTones.first()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Adaptive WhatsApp-inspired dark / light palette
    val headerBg = if (isDark) Color(0xFF0B141A) else MaterialTheme.colorScheme.surface
    val chatBg = if (isDark) Color(0xFF0B141A) else Color(0xFFECE5DD)
    val doodleColor = if (isDark) Color.White.copy(alpha = 0.048f) else Color.Black.copy(alpha = 0.045f)
    val incomingBubbleBg = if (isDark) Color(0xFF1F2C34) else Color.White
    val incomingBubbleFg = if (isDark) Color(0xFFE9EDEF) else Color(0xFF111B21)
    val composerBarBg = if (isDark) Color(0xFF0B141A) else Color(0xFFF0F2F5)
    val composerInputBg = if (isDark) Color(0xFF1F2C34) else Color.White
    val composerFg = if (isDark) Color(0xFFE9EDEF) else Color(0xFF111B21)
    val composerHint = if (isDark) Color(0xFF8696A0) else Color(0xFF667781)
    val subtleText = if (isDark) Color(0xFF8696A0) else Color(0xFF667781)
    val chipBg = if (isDark) Color(0xFF182229).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.9f)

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
    var searchOpen by rememberSaveable(conversationId) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(conversationId) { mutableStateOf("") }
    var profile by remember { mutableStateOf<ProfileTarget?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var voiceActive by remember(conversationId, state.draftVersion) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var lastVersion by remember { mutableIntStateOf(state.draftVersion) }

    val displayedMessages = remember(state.messages, searchQuery) {
        if (searchQuery.isBlank()) state.messages
        else state.messages.filter {
            it.body.contains(searchQuery, ignoreCase = true) ||
                it.senderName.contains(searchQuery, ignoreCase = true)
        }
    }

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
    LaunchedEffect(displayedMessages.lastOrNull()?.id) {
        if (searchQuery.isBlank() && displayedMessages.isNotEmpty()) list.animateScrollToItem(displayedMessages.lastIndex)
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

    Column(Modifier.fillMaxSize().background(chatBg).imePadding()) {
        // Sleek WhatsApp-style dark header with Back, Avatar, Name/Status, Search, Menu
        Surface(color = headerBg, tonalElevation = 0.dp, shadowElevation = 2.dp) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = viewModel::closeConversation) {
                        Icon(Icons.Outlined.ArrowBack, "Back to messages", tint = composerFg)
                    }
                    val memberId = item?.otherMemberId
                    Box(if (memberId != null) Modifier.clickable {
                        profile = ProfileTarget(memberId, name, item?.otherUsername.orEmpty())
                    } else Modifier) {
                        if (memberId != null) MemberAvatar(memberId, name) else InitialAvatar(name)
                    }
                    Column(
                        Modifier.weight(1f).padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = composerFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.typingMemberIds.isNotEmpty()) TypingDots(tone.accent)
                        else Text(
                            when {
                                item?.kind == "group" -> "${state.members.size} members"
                                memberId != null && memberId in state.onlineMemberIds -> "Online"
                                else -> "Direct chat"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (memberId != null && memberId in state.onlineMemberIds) tone.accent else subtleText,
                        )
                    }
                    IconButton(onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) searchQuery = ""
                    }) {
                        Icon(
                            if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                            if (searchOpen) "Close search" else "Search messages",
                            tint = composerFg,
                        )
                    }
                    Box {
                        IconButton(onClick = { options = true }) {
                            Icon(Icons.Outlined.MoreVert, "Chat options", tint = composerFg)
                        }
                        DropdownMenu(options, { options = false }) {
                            DropdownMenuItem(
                                text = { Text("Chat color") },
                                leadingIcon = { Icon(Icons.Outlined.Palette, null) },
                                onClick = { options = false; colorMenu = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Message timer") },
                                onClick = { options = false; timerMenu = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Refresh chat") },
                                onClick = { options = false; viewModel.refreshMessages(conversationId) },
                            )
                        }
                    }
                }
                AnimatedVisibility(visible = searchOpen) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Search in conversation…", color = composerHint) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = composerHint) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, "Clear search", tint = composerHint)
                            }
                        },
                        shape = RoundedCornerShape(22.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = composerInputBg,
                            unfocusedContainerColor = composerInputBg,
                            focusedTextColor = composerFg,
                            unfocusedTextColor = composerFg,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = tone.accent,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    )
                }
                HorizontalDivider(color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f))
            }
        }

        // Doodle wallpaper message area
        Box(Modifier.weight(1f).fillMaxWidth().background(chatBg)) {
            ChatDoodleWallpaper(color = doodleColor, modifier = Modifier.fillMaxSize())
            if (state.loadingMessages && state.messages.isEmpty()) ChatSkeleton()
            if (state.cachedMessages) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = chipBg,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                ) {
                    Text(
                        "Saved messages · reconnect to refresh",
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = subtleText,
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                itemsIndexed(displayedMessages, key = { _, message -> message.id }) { index, message ->
                    val day = message.sentAt.take(10)
                    val isNewDay = index == 0 || displayedMessages[index - 1].sentAt.take(10) != day
                    if (isNewDay) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Surface(shape = RoundedCornerShape(10.dp), color = chipBg) {
                                Text(
                                    formatDayChip(day),
                                    Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = subtleText,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                    val prevSameSender = !isNewDay && displayedMessages[index - 1].senderId == message.senderId
                    val quoted = message.replyTo?.let { id -> state.messages.firstOrNull { it.id == id } }
                    val quotedImageKey = quoted?.id?.let { state.imageLinks[it] }
                    ChatBubble(
                        message = message,
                        quoted = quoted,
                        quotedImageKey = quotedImageKey,
                        imageKey = state.imageLinks[message.id],
                        privacy = state.privacy[message.id],
                        mine = message.senderId == me,
                        group = item?.kind == "group",
                        showTail = !prevSameSender,
                        tone = tone,
                        bubbleStyle = bubbleStyle,
                        incomingBg = incomingBubbleBg,
                        incomingFg = incomingBubbleFg,
                        subtleText = subtleText,
                        receipt = state.receipts[message.id] ?: "sent",
                        gallery = photoGallery,
                        voiceKey = state.voiceLinks[message.id],
                        reactions = state.reactions[message.id].orEmpty(),
                        loadVoice = viewModel::downloadVoice,
                        onOpen = { viewModel.openOnce(message.id) },
                        onReply = { reply = message },
                        onReact = { reaction -> viewModel.react(message, reaction) },
                        onDelete = { viewModel.deleteMessage(message) },
                        onRetryPhoto = { viewModel.refreshMessages(conversationId) },
                    )
                }
            }
        }

        state.error?.let {
            Text(it, Modifier.background(composerBarBg).fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (lifetime != null) {
            Text(
                "New messages disappear after " + timerLabel(lifetime),
                Modifier.background(composerBarBg).fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelSmall,
                color = tone.accent,
            )
        }
        // Rich inline reply bar above composer
        reply?.let { target ->
            val accent = senderAccent(target.senderName)
            val targetPhotoKey = state.imageLinks[target.id]
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(composerBarBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(composerInputBg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(4.dp).height(52.dp).background(accent))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(target.senderName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
                    Text(
                        when {
                            target.kind == "photo" -> target.body.ifBlank { "Photo" }
                            target.kind == "voice" -> "Voice message"
                            else -> target.body
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = subtleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (targetPhotoKey != null) {
                    RemoteImage(
                        targetPhotoKey,
                        Modifier.size(48.dp).padding(2.dp).clip(RoundedCornerShape(6.dp)),
                        "Reply preview",
                        ContentScale.Crop,
                    )
                }
                IconButton(onClick = { reply = null }) {
                    Icon(Icons.Outlined.Close, "Cancel reply", tint = subtleText, modifier = Modifier.size(18.dp))
                }
            }
        }
        photo?.let { selected ->
            Row(
                Modifier.fillMaxWidth().background(composerBarBg).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AsyncImage(
                    model = Uri.parse(selected),
                    contentDescription = "Open full photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).clickable { photoPreview = true },
                )
                TextButton(onClick = { photoPreview = true }) { Text("Preview", color = tone.accent) }
                Checkbox(checked = once, onCheckedChange = { once = it }, enabled = !state.sending)
                Text("View once", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = composerFg)
                TextButton(enabled = !state.sending, onClick = { discardCamera(photo); photo = null; once = false }) { Text("Remove") }
            }
        }
        mediaError?.let {
            Text(it, Modifier.background(composerBarBg).fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        // Sleek floating pill composer bar
        Row(
            Modifier.fillMaxWidth().background(composerBarBg).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(composerInputBg)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = !state.sending && !preparing && !voiceActive,
                    onClick = { mediaMenu = true },
                ) {
                    Icon(Icons.Outlined.CameraAlt, "Add photo", tint = subtleText)
                }
                TextField(
                    value = text,
                    onValueChange = { text = it.take(6000); viewModel.updateTyping(it.isNotBlank()) },
                    modifier = Modifier.weight(1f),
                    enabled = !state.sending && !voiceActive,
                    maxLines = 5,
                    placeholder = { Text(if (photo != null) "Add a caption" else "Message", color = composerHint) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedTextColor = composerFg,
                        unfocusedTextColor = composerFg,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = tone.accent,
                    ),
                )
            }
            if (mediaMenu) ModalBottomSheet(onDismissRequest = { mediaMenu = false }) {
                Column(Modifier.padding(bottom = 20.dp)) {
                    Text("Attachments", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    DropdownMenuItem(
                        text = { Text("Take photo") },
                        leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) },
                        onClick = {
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
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Choose from gallery") },
                        leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                        onClick = {
                            mediaMenu = false; mediaError = null
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                }
            }
            key(conversationId, state.draftVersion) {
                VoiceComposer(
                    enabled = !state.sending && !preparing && !voiceActive,
                    hasText = text.isNotBlank() || photo != null,
                    onSendText = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.sendDraft(text, photo?.let { Uri.parse(it) }, reply?.id, lifetime, once)
                    },
                    onActiveChanged = { voiceActive = it },
                    onSend = { file -> viewModel.sendVoice(file, reply?.id, lifetime) },
                    accentColor = tone.accent,
                )
            }
        }
    }

    if (photoPreview && photo != null) ChatPhotoPreview(
        local = photo?.let(Uri::parse),
        caption = text,
        onCaption = { text = it.take(6000) },
        once = once,
        onOnce = { once = it },
        sending = state.sending,
        error = state.error,
        onSend = { photo?.let { viewModel.sendDraft(text, Uri.parse(it), reply?.id, lifetime, once) } },
        onClose = { photoPreview = false },
    )
    profile?.let { ProfileDialog(it, viewModel) { profile = null } }
    if (colorMenu) AlertDialog(
        onDismissRequest = { colorMenu = false },
        title = { Text("Chat color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                chatTones.forEach { choice ->
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(choice.color)
                            .border(
                                if (toneName == choice.name) BorderStroke(2.dp, choice.accent)
                                else BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                CircleShape,
                            )
                            .clickable {
                                toneName = choice.name
                                prefs.edit().putString(conversationId, choice.name).apply()
                                colorMenu = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (toneName == choice.name) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
              }
              Text("Bubble style", style = MaterialTheme.typography.titleSmall)
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Classic", "Bubble", "Capsule", "Neon", "Paws").forEach { style ->
                    FilterChip(selected = bubbleStyle == style, onClick = {
                        bubbleStyle = style
                        stylePrefs.edit().putString(conversationId, style).apply()
                    }, label = { Text(style, style = MaterialTheme.typography.labelSmall) })
                }
              }
            }
        },
        confirmButton = { TextButton(onClick = { colorMenu = false }) { Text("Close") } },
    )
    if (timerMenu) AlertDialog(
        onDismissRequest = { timerMenu = false },
        title = { Text("Disappearing messages") },
        text = {
            Column {
                listOf<Int?>(null, 86400, 604800, 7776000).forEach { duration ->
                    TextButton(onClick = { lifetime = duration; timerMenu = false }) { Text(timerLabel(duration)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { timerMenu = false }) { Text("Cancel") } },
    )
    state.openedPhoto?.let { photoBitmap ->
        AlertDialog(
            onDismissRequest = viewModel::closeOnce,
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("View once") },
            text = { Image(photoBitmap.asImageBitmap(), "One time photo", Modifier.fillMaxWidth().heightIn(max = 420.dp)) },
            confirmButton = { TextButton(onClick = viewModel::closeOnce) { Text("Close photo") } },
        )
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
    quotedImageKey: String?,
    imageKey: String?,
    privacy: MessagePrivacy?,
    mine: Boolean,
    group: Boolean,
    showTail: Boolean,
    tone: ChatTone,
    bubbleStyle: String,
    incomingBg: Color,
    incomingFg: Color,
    subtleText: Color,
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
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    val offset by animateFloatAsState(
        drag,
        animationSpec = tween(if (dragging || ThemePreference.reducedMotion) 0 else 180),
        label = "Reply swipe",
    )
    val latestReply by rememberUpdatedState(onReply)
    var entered by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(message.id) { entered = true }
    val appearance by animateFloatAsState(
        if (entered) 1f else 0f,
        animationSpec = tween(if (ThemePreference.reducedMotion) 0 else 160),
        label = "Message arrival",
    )

    val isPhotoBubble = message.deletedAt == null && privacy?.viewOnce != true && message.kind == "photo"
    val isPhotoOnly = isPhotoBubble && message.body.isBlank()
    val timestamp = remember(message.sentAt) { formatMessageTime(message.sentAt) }
    val timeTint = if (mine) Color.White.copy(alpha = 0.72f) else subtleText

    val bubbleShape = when (bubbleStyle) {
        "Bubble" -> RoundedCornerShape(24.dp)
        "Capsule" -> RoundedCornerShape(32.dp)
        "Neon" -> RoundedCornerShape(20.dp)
        "Paws" -> RoundedCornerShape(24.dp)
        else -> RoundedCornerShape(
        topStart = if (!mine && showTail) 3.dp else 14.dp,
        topEnd = if (mine && showTail) 3.dp else 14.dp,
        bottomStart = 14.dp,
        bottomEnd = 14.dp,
    ) }

    val quickActionButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f))
                .border(BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f)), CircleShape)
                .clickable(onClick = onReply),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Reply,
                contentDescription = "Reply to message",
                tint = Color.White,
                modifier = Modifier.size(16.dp).graphicsLayer { scaleX = if (mine) -1f else 1f },
            )
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = if (showTail) 4.dp else 0.dp)
            .graphicsLayer { alpha = appearance; translationY = (1f - appearance) * 6.dp.toPx() },
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mine && isPhotoBubble) {
            quickActionButton()
            Spacer(Modifier.width(8.dp))
        }
        Box(
            Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .pointerInput(message.id) {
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
                },
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = if (isPhotoBubble) 216.dp else 92.dp, max = if (isPhotoBubble) 288.dp else 304.dp)
                    .drawBehind {
                        if (bubbleStyle == "Paws") {
                            val paw = if (mine) Color.White.copy(alpha = .19f) else tone.accent.copy(alpha = .20f)
                            fun drawPaw(cx: Float, cy: Float, scale: Float) {
                                drawCircle(paw, 6.dp.toPx() * scale, androidx.compose.ui.geometry.Offset(cx, cy + 5.dp.toPx() * scale))
                                drawCircle(paw, 2.4.dp.toPx() * scale, androidx.compose.ui.geometry.Offset(cx - 7.dp.toPx() * scale, cy - 1.dp.toPx() * scale))
                                drawCircle(paw, 2.4.dp.toPx() * scale, androidx.compose.ui.geometry.Offset(cx - 2.dp.toPx() * scale, cy - 6.dp.toPx() * scale))
                                drawCircle(paw, 2.4.dp.toPx() * scale, androidx.compose.ui.geometry.Offset(cx + 4.dp.toPx() * scale, cy - 5.dp.toPx() * scale))
                                drawCircle(paw, 2.4.dp.toPx() * scale, androidx.compose.ui.geometry.Offset(cx + 8.dp.toPx() * scale, cy))
                            }
                            drawPaw(size.width - 19.dp.toPx(), 19.dp.toPx(), 1f)
                            if (size.height > 100.dp.toPx()) drawPaw(18.dp.toPx(), size.height - 18.dp.toPx(), .72f)
                        }
                    }
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { menu = true },
                        onDoubleClick = { if (message.deletedAt == null) onReact("like") },
                    ),
                shape = bubbleShape,
                color = if (mine) tone.color else incomingBg,
                contentColor = if (mine) Color.White else incomingFg,
                border = if (bubbleStyle == "Neon") BorderStroke(1.5.dp, tone.accent)
                else if (mine) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
                else BorderStroke(0.5.dp, Color.White.copy(alpha = 0.06f)),
                shadowElevation = 1.dp,
            ) {
                Column(
                    modifier = if (isPhotoBubble) Modifier.padding(4.dp)
                    else Modifier.padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!mine && group) {
                        Text(
                            message.senderName,
                            modifier = if (isPhotoBubble) Modifier.padding(horizontal = 6.dp, vertical = 2.dp) else Modifier,
                            style = MaterialTheme.typography.labelMedium,
                            color = senderAccent(message.senderName),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (message.replyTo != null) {
                        QuotedReplyCard(
                            quoted = quoted,
                            quotedImageKey = quotedImageKey,
                            mine = mine,
                            tone = tone,
                        )
                    }
                    when {
                        message.deletedAt != null -> {
                            Text(
                                "Message deleted",
                                style = MaterialTheme.typography.bodySmall,
                                color = timeTint,
                            )
                        }
                        privacy?.viewOnce == true -> {
                            TextButton(
                                enabled = !mine && !privacy.opened,
                                onClick = onOpen,
                                colors = ButtonDefaults.textButtonColors(contentColor = if (mine) Color.White else tone.accent),
                            ) {
                                Text(if (mine) "View once photo" else if (privacy.opened) "Photo opened" else "Open photo once")
                            }
                        }
                        message.kind == "voice" -> {
                            if (voiceKey != null) VoicePlayer(load = { loadVoice(voiceKey) })
                            else Text("Voice message unavailable", style = MaterialTheme.typography.bodySmall)
                        }
                        isPhotoBubble -> {
                            if (imageKey != null) {
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
                                    ChatPhotoImage(
                                        modifier = Modifier.fillMaxWidth().clickable { showPhoto = true },
                                        key = imageKey,
                                        contentScale = ContentScale.Crop,
                                        minHeight = 140.dp,
                                        maxHeight = 360.dp,
                                    )
                                    if (isPhotoOnly) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(timestamp, color = Color.White, fontSize = 11.sp)
                                            if (mine) ReadReceiptIcon(receipt, Color.White.copy(alpha = 0.85f))
                                        }
                                    }
                                }
                            } else {
                                TextButton(onClick = onRetryPhoto) {
                                    Text("Photo unavailable · Retry", color = if (mine) Color.White else tone.accent)
                                }
                            }
                            if (message.body.isNotBlank()) {
                                Text(
                                    message.body,
                                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                        else -> Text(message.body, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                    }
                    if (reactions.isNotEmpty()) {
                        Row(
                            Modifier
                                .padding(horizontal = if (isPhotoBubble) 4.dp else 0.dp)
                                .then(if (ThemePreference.reducedMotion) Modifier else Modifier.animateContentSize())
                                .clip(CircleShape)
                                .background(if (mine) Color.Black.copy(alpha = 0.24f) else tone.accent.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            reactions.groupBy { it.reaction }.forEach { (reaction, entries) ->
                                AnimatedReaction(reaction, entries.size)
                            }
                        }
                    }
                    if (!isPhotoOnly) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(end = if (isPhotoBubble) 6.dp else 0.dp, bottom = if (isPhotoBubble) 2.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(timestamp, fontSize = 11.sp, color = timeTint)
                            if (mine) ReadReceiptIcon(receipt, timeTint)
                        }
                    }
                }
            }
            if (menu) Dialog(onDismissRequest = { menu = false }) {
                val view = LocalView.current
                SideEffect {
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        val window = (view.parent as? DialogWindowProvider)?.window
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
                        if (mine && message.deletedAt == null) TextButton(onClick = { menu = false; onDelete() }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { menu = false }) { Text("Close") }
                    }
                }
            }
        }
        if (!mine && isPhotoBubble) {
            Spacer(Modifier.width(8.dp))
            quickActionButton()
        }
    }
    if (showPhoto && imageKey != null) ChatPhotoPreview(key = imageKey, gallery = gallery, onClose = { showPhoto = false })
    if (details) AlertDialog(
        onDismissRequest = { details = false },
        title = { Text("Message details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("From " + message.senderName)
                Text("Sent " + message.sentAt.replace('T', ' '))
                if (mine) Text("Status: " + receipt.replaceFirstChar { it.uppercase() })
                message.editedAt?.let { Text("Edited " + it.replace('T', ' ')) }
                privacy?.expiresAt?.let { Text("Expires " + it.replace('T', ' ')) }
                if (privacy?.viewOnce == true) Text("View once")
            }
        },
        confirmButton = { TextButton(onClick = { details = false }) { Text("Close") } },
    )
}

@Composable
private fun QuotedReplyCard(
    quoted: ConversationMessage?,
    quotedImageKey: String?,
    mine: Boolean,
    tone: ChatTone,
) {
    val label = quoted?.senderName ?: "Reply"
    val accent = senderAccent(label)
    val bg = if (mine) Color.Black.copy(alpha = 0.24f) else tone.accent.copy(alpha = 0.12f)
    val textColor = if (mine) Color.White.copy(alpha = 0.80f) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.5.dp).fillMaxHeight().background(accent))
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    quoted?.kind == "photo" && quoted.deletedAt == null -> Icon(
                        Icons.Outlined.Image,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(13.dp),
                    )
                    quoted?.kind == "voice" && quoted.deletedAt == null -> Icon(
                        Icons.Outlined.Mic,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = when {
                        quoted == null || quoted.deletedAt != null -> "Original message unavailable"
                        quoted.kind == "photo" -> quoted.body.ifBlank { "Photo" }
                        quoted.kind == "voice" -> "Voice message"
                        else -> quoted.body
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp,
                )
            }
        }
        if (quoted != null && quoted.deletedAt == null && quoted.kind == "photo" && quotedImageKey != null) {
            RemoteImage(
                quotedImageKey,
                Modifier.size(54.dp).padding(start = 2.dp),
                "Quoted photo",
                ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun ReadReceiptIcon(receipt: String, fallbackTint: Color) {
    Icon(
        imageVector = if (receipt == "sent") Icons.Outlined.Done else Icons.Outlined.DoneAll,
        contentDescription = when (receipt) {
            "read" -> "Read"
            "delivered" -> "Delivered"
            else -> "Sent"
        },
        tint = if (receipt == "read") ReadTickCyan else fallbackTint,
        modifier = Modifier.size(15.dp),
    )
}

/** Lightweight vector doodle wallpaper tiled subtly behind chat messages. */
@Composable
private fun ChatDoodleWallpaper(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 78.dp.toPx()
        val stroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val cols = (size.width / cell).toInt() + 2
        val rows = (size.height / cell).toInt() + 2
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val shift = if (row % 2 == 0) 0f else cell * 0.45f
                val cx = col * cell + shift
                val cy = row * cell + cell * 0.4f
                val pattern = (row * 7 + col * 3) % 8
                val angle = ((row * 19 + col * 11) % 30 - 15).toFloat()
                rotate(degrees = angle, pivot = Offset(cx, cy)) {
                    drawDoodleGlyph(pattern, Offset(cx, cy), cell * 0.22f, color, stroke)
                }
            }
        }
    }
}

private fun DrawScope.drawDoodleGlyph(pattern: Int, c: Offset, r: Float, color: Color, stroke: Stroke) {
    when (pattern) {
        0 -> { // Chat bubble
            drawRoundRect(
                color, Offset(c.x - r, c.y - r * 0.72f), Size(r * 2f, r * 1.35f),
                CornerRadius(r * 0.45f), style = stroke,
            )
            val tail = Path().apply {
                moveTo(c.x - r * 0.4f, c.y + r * 0.62f)
                lineTo(c.x - r * 0.65f, c.y + r * 1.0f)
                lineTo(c.x - r * 0.05f, c.y + r * 0.62f)
            }
            drawPath(tail, color, style = stroke)
        }
        1 -> { // 4-point sparkle star
            val star = Path().apply {
                moveTo(c.x, c.y - r)
                quadraticBezierTo(c.x, c.y, c.x + r, c.y)
                quadraticBezierTo(c.x, c.y, c.x, c.y + r)
                quadraticBezierTo(c.x, c.y, c.x - r, c.y)
                quadraticBezierTo(c.x, c.y, c.x, c.y - r)
                close()
            }
            drawPath(star, color, style = stroke)
        }
        2 -> { // Camera outline
            drawRoundRect(
                color, Offset(c.x - r, c.y - r * 0.55f), Size(r * 2f, r * 1.35f),
                CornerRadius(r * 0.28f), style = stroke,
            )
            drawCircle(color, r * 0.36f, Offset(c.x, c.y + r * 0.12f), style = stroke)
            drawRoundRect(
                color, Offset(c.x - r * 0.38f, c.y - r * 0.85f), Size(r * 0.76f, r * 0.3f),
                CornerRadius(r * 0.1f), style = stroke,
            )
        }
        3 -> { // Heart
            val heart = Path().apply {
                moveTo(c.x, c.y + r * 0.75f)
                cubicTo(c.x - r * 1.2f, c.y + r * 0.05f, c.x - r * 0.9f, c.y - r * 0.95f, c.x, c.y - r * 0.25f)
                cubicTo(c.x + r * 0.9f, c.y - r * 0.95f, c.x + r * 1.2f, c.y + r * 0.05f, c.x, c.y + r * 0.75f)
            }
            drawPath(heart, color, style = stroke)
        }
        4 -> { // Paper plane
            val plane = Path().apply {
                moveTo(c.x - r, c.y)
                lineTo(c.x + r, c.y - r * 0.65f)
                lineTo(c.x + r * 0.25f, c.y + r * 0.8f)
                lineTo(c.x - r * 0.15f, c.y + r * 0.15f)
                close()
            }
            drawPath(plane, color, style = stroke)
        }
        5 -> { // Concentric circle + dots
            drawCircle(color, r * 0.7f, c, style = stroke)
            drawCircle(color, r * 0.24f, c, style = stroke)
            drawCircle(color, r * 0.12f, Offset(c.x + r * 1.05f, c.y - r * 0.6f))
        }
        6 -> { // Music note
            drawCircle(color, r * 0.3f, Offset(c.x - r * 0.32f, c.y + r * 0.55f), style = stroke)
            drawLine(color, Offset(c.x - r * 0.04f, c.y + r * 0.5f), Offset(c.x - r * 0.04f, c.y - r * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, Offset(c.x - r * 0.04f, c.y - r * 0.75f), Offset(c.x + r * 0.62f, c.y - r * 0.45f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        else -> { // Diamond + mini spark
            val diamond = Path().apply {
                moveTo(c.x, c.y - r * 0.8f)
                lineTo(c.x + r * 0.75f, c.y)
                lineTo(c.x, c.y + r * 0.8f)
                lineTo(c.x - r * 0.75f, c.y)
                close()
            }
            drawPath(diamond, color, style = stroke)
            drawCircle(color, r * 0.12f, Offset(c.x - r * 0.9f, c.y - r * 0.75f))
        }
    }
}

@Composable
private fun TypingDots(color: Color) {
    if (ThemePreference.reducedMotion) {
        Text("typing…", style = MaterialTheme.typography.bodySmall, color = color)
        return
    }
    val transition = rememberInfiniteTransition(label = "Typing")
    val phase by transition.animateFloat(
        0f, 3f,
        infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "Typing dots",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("typing", style = MaterialTheme.typography.bodySmall, color = color)
        repeat(3) { index ->
            Box(Modifier.size(4.5.dp).background(color.copy(alpha = if (phase.toInt() == index) 1f else 0.35f), CircleShape))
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
    val scale = remember(reaction) { Animatable(1f) }
    LaunchedEffect(reaction, count) {
        if (!ThemePreference.reducedMotion) {
            scale.snapTo(0.85f)
            scale.animateTo(1f, spring())
        }
    }
    Text(
        reactionEmoji(reaction) + " " + count,
        Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        style = MaterialTheme.typography.labelMedium,
    )
}
