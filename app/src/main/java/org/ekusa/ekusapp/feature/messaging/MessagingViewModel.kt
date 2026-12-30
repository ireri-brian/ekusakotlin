package org.ekusa.ekusapp.feature.messaging

import org.ekusa.ekusapp.core.network.userMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.presenceDataFlow
import io.github.jan.supabase.realtime.track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import org.ekusa.ekusapp.feature.membership.MemberProfile
import android.net.Uri
import org.ekusa.ekusapp.core.media.ImageStore
import org.ekusa.ekusapp.core.data.OfflineCache
import kotlinx.coroutines.withContext
import android.graphics.Bitmap
import org.ekusa.ekusapp.feature.profile.ProfilePost

@Serializable
private data class PublicHighlight(@SerialName("post_id") val postId: String)

data class MessagingState(
    val loading: Boolean = true,
    val loadingMessages: Boolean = false,
    val cached: Boolean = false,
    val cachedMessages: Boolean = false,
    val sending: Boolean = false,
    val conversations: List<ConversationSummary> = emptyList(),
    val activeConversationId: String? = null,
    val messages: List<ConversationMessage> = emptyList(),
    val imageLinks: Map<String, String> = emptyMap(),
    val voiceLinks: Map<String, String> = emptyMap(),
    val reactions: Map<String, List<ReactionRow>> = emptyMap(),
    val privacy: Map<String, MessagePrivacy> = emptyMap(),
    val openedPhoto: Bitmap? = null,
    val photoOpening: Boolean = false,
    val members: List<ConversationMember> = emptyList(),
    val typingMemberIds: Set<String> = emptySet(),
    val onlineMemberIds: Set<String> = emptySet(),
    val people: List<MemberProfile> = emptyList(),
    val peopleLoading: Boolean = false,
    val peopleError: String? = null,
    val receipts: Map<String, String> = emptyMap(),
    val draftVersion: Int = 0,
    val error: String? = null,
    val info: String? = null,
    val notes: List<MessageNote> = emptyList(),
)

@Serializable
data class MessageNote(
    @SerialName("author_id") val authorId: String,
    @SerialName("full_name") val fullName: String,
    val username: String,
    val body: String,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
private data class ReactionChange(@SerialName("message_id") val messageId: String, @SerialName("member_id") val memberId: String, val reaction: String)

@Serializable
private data class TypingEvent(@SerialName("member_id") val memberId: String, @SerialName("is_typing") val isTyping: Boolean)

@Serializable
private data class PresenceState(@SerialName("member_id") val memberId: String)

@Serializable
private data class CachedChat(
    val messages: List<ConversationMessage>,
    val links: Map<String, String>,
    val privacy: Map<String, MessagePrivacy>,
)

@HiltViewModel
class MessagingViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore, private val offline: OfflineCache, private val voice: VoiceStore) : ViewModel() {
    private val mutableState = MutableStateFlow(MessagingState())
    val state: StateFlow<MessagingState> = mutableState.asStateFlow()
    fun currentUserId(): String? = userId ?: supabase.auth.currentSessionOrNull()?.user?.id
    fun saveNote(text: String) {
        val clean = text.trim().take(60)
        viewModelScope.launch {
            runCatching { supabase.postgrest.rpc("set_message_note", buildJsonObject { put("note_text", clean) }) }
                .onSuccess { refreshInbox(silent = true) }
                .onFailure { mutableState.value = mutableState.value.copy(error = it.userMessage("Could not save your note.")) }
        }
    }
    private var userId: String? = null
    private var realtimeChannel: RealtimeChannel? = null
    private var realtimeCollector: Job? = null
    private var typingCollector: Job? = null
    private var presenceCollector: Job? = null
    private var typingStopJob: Job? = null
    private var peopleSearchJob: Job? = null
    private var chatPreloadJob: Job? = null
    private var isLocallyTyping = false
    private val typingTimeouts = mutableMapOf<String, Job>()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init { refreshInbox() }

    fun refreshInbox(silent: Boolean = false) {
        viewModelScope.launch {
            runCatching { supabase.postgrest.rpc("get_message_notes").decodeList<MessageNote>() }
                .onSuccess { mutableState.value = mutableState.value.copy(notes = it) }
            if (!silent) mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                userId = supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
                if (mutableState.value.conversations.isEmpty()) {
                    val saved = withContext(Dispatchers.IO) { offline.read<List<ConversationSummary>>(userId, "chat:inbox") }
                    if (saved != null) mutableState.value = mutableState.value.copy(conversations = saved, cached = true)
                }
                if (!offline.isOnline()) {
                    mutableState.value = mutableState.value.copy(loading = false, error = if (mutableState.value.cached) null else "Connect to the internet to load conversations.")
                    return@launch
                }
                val items = supabase.postgrest.rpc("get_conversation_inbox").decodeList<ConversationSummary>()
                mutableState.value = mutableState.value.copy(loading = false, conversations = items, cached = false)
                withContext(Dispatchers.IO) { offline.write(userId, "chat:inbox", items.map { it.copy(latestBody = null) }) }
                preloadChats(userId, items)
                runCatching { supabase.postgrest.rpc("ack_chat_delivery") }
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = if (mutableState.value.cached) null else error.userMessage("Could not load messages."))
            }
        }
    }

    // Fetch snapshots without marking conversations read or claiming view-once photos.
    private fun preloadChats(account: String?, conversations: List<ConversationSummary>) {
        if (account == null || chatPreloadJob?.isActive == true) return
        chatPreloadJob = viewModelScope.launch {
            for (conversation in conversations.take(10)) {
                val cacheKey = "chat:${conversation.id}"
                val alreadySaved = withContext(Dispatchers.IO) { offline.read<CachedChat>(account, cacheKey) != null }
                if (alreadySaved || !offline.isOnline()) continue
                try {
                    val messages = supabase.postgrest.rpc("get_conversation_messages", buildJsonObject {
                        put("target_conversation", conversation.id); put("page_size", 80)
                    }).decodeList<ConversationMessage>()
                    val privacy = supabase.postgrest.rpc("get_chat_message_privacy", buildJsonObject {
                        put("target_conversation", conversation.id)
                    }).decodeList<MessagePrivacy>().associateBy { it.id }
                    val safe = messages.filter { privacy[it.id]?.let { p -> !p.viewOnce && p.expiresAt == null } == true && it.deletedAt == null }
                    val ids = safe.map { it.id }.toSet()
                    val links = images.links("message", safe.filter { it.kind == "photo" }.map { it.id })
                    withContext(Dispatchers.IO) {
                        offline.write(account, cacheKey, CachedChat(safe, links, privacy.filterKeys { it in ids }))
                    }
                    images.prefetch(links.values)
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (_: Exception) { /* A later sync can retry this conversation. */ }
            }
        }
    }

    fun searchPeople(query: String) {
        peopleSearchJob?.cancel()
        mutableState.value = mutableState.value.copy(people = emptyList(), peopleLoading = false, peopleError = null)
        val clean = query.trim().removePrefix("@")
        if (clean.isNotEmpty() && clean.length < 2) return
        peopleSearchJob = viewModelScope.launch {
            delay(300)
            mutableState.value = mutableState.value.copy(peopleLoading = true)
            try {
                val people = supabase.postgrest.rpc("search_member_directory", buildJsonObject {
                    put("search_text", clean); put("page_size", 40)
                }).decodeList<MemberProfile>().filter { it.id != currentUserId() }
                mutableState.value = mutableState.value.copy(people = people, peopleLoading = false)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(peopleLoading = false, peopleError = error.userMessage("Could not find members."))
            }
        }
    }

    suspend fun findProfile(id: String, username: String): MemberProfile? = runCatching {
        supabase.postgrest.rpc("search_member_directory", buildJsonObject {
            put("search_text", username); put("page_size", 80)
        }).decodeList<MemberProfile>().firstOrNull { it.id == id }
    }.getOrNull()

    suspend fun publicHighlights(id: String): Pair<List<ProfilePost>, Map<String, String>> = runCatching {
        val ids = supabase.from("profile_highlights").select(Columns.list("post_id")) {
            filter { eq("member_id", id) }
        }.decodeList<PublicHighlight>().map { it.postId }.toSet()
        val posts = if (ids.isEmpty()) emptyList() else supabase.from("posts").select(Columns.list("id", "body")) {
            filter { eq("author_id", id) }
        }.decodeList<ProfilePost>().filter { it.id in ids }
        posts to images.links("post", posts.map { it.id })
    }.getOrElse { emptyList<ProfilePost>() to emptyMap() }

    fun startDirectMember(member: MemberProfile) {
        viewModelScope.launch {
            try {
                val id = supabase.postgrest.rpc("create_direct_conversation", buildJsonObject {
                    put("other_member", member.id)
                }).decodeAs<String>()
                if (mutableState.value.conversations.none { it.id == id }) {
                    val summary = ConversationSummary(id = id, kind = "direct", otherMemberId = member.id,
                        otherName = member.fullName, otherUsername = member.username)
                    mutableState.value = mutableState.value.copy(conversations = listOf(summary) + mutableState.value.conversations)
                }
                openConversation(id)
                refreshInbox()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(peopleError = error.userMessage("Could not start conversation."))
            }
        }
    }

    fun refreshReceipts(conversationId: String) {
        viewModelScope.launch {
            runCatching {
                supabase.postgrest.rpc("get_direct_chat_receipts", buildJsonObject { put("target_conversation", conversationId) })
                    .decodeList<DirectReceipt>().associate { it.messageId to it.receipt }
            }.onSuccess { receipts ->
                if (mutableState.value.activeConversationId == conversationId)
                    mutableState.value = mutableState.value.copy(receipts = receipts)
            }
        }
    }

    suspend fun downloadVoice(key: String): java.io.File = voice.download(key)

    fun sendVoice(file: java.io.File, replyTo: String?, lifetime: Int?) {
        val conversation = mutableState.value.activeConversationId ?: return
        if (mutableState.value.sending) return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(sending = true, error = null)
            try {
                val key = voice.upload(file, conversation)
                supabase.postgrest.rpc("send_voice_message", buildJsonObject {
                    put("target_conversation", conversation); put("audio_key", key)
                    if (replyTo != null) put("reply_id", replyTo)
                    if (lifetime != null) put("lifetime_seconds", lifetime)
                })
                mutableState.value = mutableState.value.copy(sending = false, draftVersion = mutableState.value.draftVersion + 1)
                loadMessages(conversation)
                refreshInbox()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(sending = false, error = error.userMessage("Could not send voice message."))
            }
        }
    }

    private suspend fun loadReactions(ids: List<String>): Map<String, List<ReactionRow>> = if (ids.isEmpty()) emptyMap() else
        supabase.postgrest.rpc("get_message_reactions", buildJsonObject {
            put("target_ids", kotlinx.serialization.json.JsonArray(ids.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }).decodeList<ReactionRow>().groupBy { it.messageId }

    fun sendDraft(body: String, photo: Uri?, replyTo: String?, lifetime: Int?, once: Boolean) {
        val conversation = mutableState.value.activeConversationId ?: return
        val clean = body.trim().take(6000)
        if (mutableState.value.sending || (clean.isEmpty() && photo == null)) return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(sending = true, error = null, info = null)
            try {
                if (photo != null) {
                    val key = images.upload(photo)
                    supabase.postgrest.rpc("send_chat_photo", buildJsonObject {
                        put("target_conversation", conversation); put("image_key", key); put("caption", clean)
                        if (replyTo != null) put("reply_id", replyTo)
                        if (lifetime != null) put("lifetime_seconds", lifetime)
                        put("open_once", once)
                    })
                } else {
                    supabase.postgrest.rpc("send_private_message", buildJsonObject {
                        put("target_conversation", conversation); put("message_body", clean)
                        if (replyTo != null) put("reply_id", replyTo)
                        if (lifetime != null) put("lifetime_seconds", lifetime)
                    })
                }
                mutableState.value = mutableState.value.copy(sending = false, draftVersion = mutableState.value.draftVersion + 1)
                loadMessages(conversation)
                refreshInbox()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(sending = false, error = error.userMessage("Could not send message."))
            }
        }
    }

    fun startDirect(username: String) {
        val query = username.trim().removePrefix("@").lowercase()
        if (query.length < 3) { mutableState.value = mutableState.value.copy(error = "Enter a member username."); return }
        viewModelScope.launch {
            try {
                val candidate = supabase.postgrest.rpc("search_member_directory", buildJsonObject {
                    put("search_text", query); put("page_size", 5)
                }).decodeList<MemberProfile>().firstOrNull { it.username == query }
                require(candidate != null) { "No member found with that username." }
                val response = supabase.postgrest.rpc("create_direct_conversation", buildJsonObject { put("other_member", candidate.id) })
                val conversationId = response.decodeAs<String>()
                refreshInbox()
                openConversation(conversationId)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not start conversation."))
            }
        }
    }

    fun createGroup(title: String, usernames: String) {
        val names = usernames.split(',').map { it.trim().removePrefix("@").lowercase() }.filter(String::isNotBlank).distinct()
        if (title.trim().length !in 2..80) { mutableState.value = mutableState.value.copy(error = "Group name must be 2–80 characters."); return }
        viewModelScope.launch {
            try {
                val ids = names.map { name ->
                    supabase.postgrest.rpc("search_member_directory", buildJsonObject { put("search_text", name); put("page_size", 5) })
                        .decodeList<MemberProfile>().firstOrNull { it.username == name }?.id
                        ?: error("Member @$name was not found")
                }
                val response = supabase.postgrest.rpc("create_group_conversation", buildJsonObject {
                    put("group_title", title.trim())
                    put("invitees", buildJsonArray { ids.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                })
                val conversationId = response.decodeAs<String>()
                refreshInbox()
                openConversation(conversationId)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not create group."))
            }
        }
    }

    fun openConversation(conversationId: String) {
        if (mutableState.value.activeConversationId != conversationId) {
            updateTyping(false)
            typingTimeouts.values.forEach { it.cancel() }
            typingTimeouts.clear()
            isLocallyTyping = false
        }
        mutableState.value = mutableState.value.copy(
            activeConversationId = conversationId,
            messages = emptyList(),
            imageLinks = emptyMap(), privacy = emptyMap(), cachedMessages = false,
            members = emptyList(),
            typingMemberIds = emptySet(),
            onlineMemberIds = emptySet(),
            receipts = emptyMap(),
            error = null,
        )
        loadMessages(conversationId)
        loadMembers(conversationId)
        startRealtime(conversationId)
    }

    fun closeConversation() {
        updateTyping(false)
        typingTimeouts.values.forEach { it.cancel() }
        typingTimeouts.clear()
        mutableState.value = mutableState.value.copy(
            activeConversationId = null,
            messages = emptyList(),
            members = emptyList(),
            typingMemberIds = emptySet(),
            onlineMemberIds = emptySet(),
            receipts = emptyMap(),
        )
        realtimeCollector?.cancel()
        typingCollector?.cancel()
        presenceCollector?.cancel()
        realtimeChannel?.let { channel -> cleanupScope.launch { runCatching { supabase.realtime.removeChannel(channel) } } }
        realtimeChannel = null
        realtimeCollector = null
        typingCollector = null
        presenceCollector = null
    }

    fun updateTyping(typing: Boolean) {
        val conversationId = mutableState.value.activeConversationId ?: return
        val memberId = userId ?: supabase.auth.currentSessionOrNull()?.user?.id ?: return
        val channel = realtimeChannel
        typingStopJob?.cancel()
        if (!typing) {
            if (isLocallyTyping) {
                isLocallyTyping = false
                viewModelScope.launch {
                    runCatching { channel?.broadcast("typing", TypingEvent(memberId, false)) }
                }
            }
            return
        }
        if (!isLocallyTyping) {
            isLocallyTyping = true
            viewModelScope.launch {
                if (mutableState.value.activeConversationId == conversationId) {
                    runCatching { channel?.broadcast("typing", TypingEvent(memberId, true)) }
                }
            }
        }
        typingStopJob = viewModelScope.launch {
            delay(2200)
            isLocallyTyping = false
            if (mutableState.value.activeConversationId == conversationId) {
                runCatching { channel?.broadcast("typing", TypingEvent(memberId, false)) }
            }
        }
    }

    fun sendMessage(body: String, replyTo: String? = null, lifetime: Int? = null) {
        val conversation = mutableState.value.activeConversationId ?: return
        if (currentUserId() == null) return
        val clean = body.trim()
        if (clean.isEmpty() || clean.length > 6000) return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(sending = true, error = null)
            try {
                supabase.postgrest.rpc("send_private_message", buildJsonObject {
                    put("target_conversation", conversation); put("message_body", clean)
                    if (replyTo != null) put("reply_id", replyTo)
                    if (lifetime != null) put("lifetime_seconds", lifetime)
                })
                mutableState.value = mutableState.value.copy(sending = false)
                loadMessages(conversation)
                refreshInbox()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(sending = false, error = error.userMessage("Could not send message."))
            }
        }
    }

    fun sendPhoto(uri: Uri, replyTo: String? = null, lifetime: Int? = null, once: Boolean = false) {
        val conversation = mutableState.value.activeConversationId ?: return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(sending = true, error = null, info = null)
            try {
                val key = images.upload(uri)
                supabase.postgrest.rpc("send_private_message", buildJsonObject {
                    put("target_conversation", conversation); put("message_body", ""); put("image_key", key)
                    if (replyTo != null) put("reply_id", replyTo)
                    if (lifetime != null) put("lifetime_seconds", lifetime)
                    put("open_once", once)
                })
                mutableState.value = mutableState.value.copy(sending = false, info = "Photo sent.")
                loadMessages(conversation)
                refreshInbox()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(sending = false, error = error.userMessage("Could not send photo."))
            }
        }
    }

    fun openOnce(messageId: String) {
        if (mutableState.value.photoOpening) return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(photoOpening = true, error = null)
            try {
                val photo = images.openOnce(messageId)
                mutableState.value = mutableState.value.copy(photoOpening = false, openedPhoto = photo,
                    error = if (photo == null) "Photo already opened or unavailable." else null)
                mutableState.value.activeConversationId?.let(::loadMessages)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(photoOpening = false, error = error.userMessage("Could not open photo."))
            }
        }
    }

    fun closeOnce() { mutableState.value = mutableState.value.copy(openedPhoto = null) }

    fun deleteMessage(message: ConversationMessage) {
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc("delete_message_for_everyone", buildJsonObject { put("target_message", message.id) })
                loadMessages(message.conversationId)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not delete message."))
            }
        }
    }

    fun refreshReactions(conversationId: String) = viewModelScope.launch {
        val current = mutableState.value
        if (current.activeConversationId != conversationId) return@launch
        runCatching { loadReactions(current.messages.map { it.id }) }.onSuccess { reactions ->
            if (mutableState.value.activeConversationId == conversationId)
                mutableState.value = mutableState.value.copy(reactions = reactions)
        }
    }

    fun react(message: ConversationMessage, reaction: String = "like") {
        val me = userId ?: return
        viewModelScope.launch {
            try {
                val existing = supabase.from("message_reactions").select {
                    filter { eq("message_id", message.id); eq("member_id", me) }
                }.decodeList<ReactionChange>().firstOrNull()
                if (existing?.reaction == reaction) {
                    supabase.from("message_reactions").delete { filter { eq("message_id", message.id); eq("member_id", me) } }
                } else {
                    if (existing != null) supabase.from("message_reactions").delete { filter { eq("message_id", message.id); eq("member_id", me) } }
                    supabase.from("message_reactions").insert(ReactionChange(message.id, me, reaction))
                }
                val reactions = loadReactions(mutableState.value.messages.map { it.id })
                mutableState.value = mutableState.value.copy(reactions = reactions)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not react to message."))
            }
        }
    }

    fun refreshMessages(conversationId: String) {
        if (mutableState.value.activeConversationId == conversationId) loadMessages(conversationId)
    }

    private fun loadMessages(conversationId: String) {
        if (mutableState.value.activeConversationId != conversationId) return
        viewModelScope.launch {
            val account = userId ?: supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
            if (mutableState.value.messages.isEmpty()) {
                val saved = withContext(Dispatchers.IO) { offline.read<CachedChat>(account, "chat:$conversationId") }
                if (saved != null && mutableState.value.activeConversationId == conversationId) {
                    mutableState.value = mutableState.value.copy(messages = saved.messages, imageLinks = saved.links,
                        privacy = saved.privacy, cachedMessages = true)
                }
            }
            if (mutableState.value.activeConversationId != conversationId) return@launch
            if (!offline.isOnline()) {
                mutableState.value = mutableState.value.copy(loadingMessages = false,
                    error = if (mutableState.value.cachedMessages) null else "Connect to the internet to load this conversation.")
                return@launch
            }
            mutableState.value = mutableState.value.copy(loadingMessages = true)
            try {
                val messages = supabase.postgrest.rpc("get_conversation_messages", buildJsonObject {
                    put("target_conversation", conversationId); put("page_size", 80)
                }).decodeList<ConversationMessage>()
                val privacy = supabase.postgrest.rpc("get_chat_message_privacy", buildJsonObject {
                    put("target_conversation", conversationId)
                }).decodeList<MessagePrivacy>().associateBy { it.id }
                // Never request ordinary image links for view-once messages.
                val links = runCatching {
                    images.links("message", messages.filter {
                        it.kind == "photo" && privacy[it.id]?.viewOnce == false && it.deletedAt == null
                    }.map { it.id })
                }.getOrDefault(emptyMap())
                val voiceLinks = runCatching {
                    val ids = messages.filter { it.kind == "voice" && it.deletedAt == null }.map { it.id }
                    if (ids.isEmpty()) emptyMap() else supabase.postgrest.rpc("get_voice_links", buildJsonObject {
                        put("target_ids", kotlinx.serialization.json.JsonArray(ids.map { kotlinx.serialization.json.JsonPrimitive(it) }))
                    }).decodeList<org.ekusa.ekusapp.core.media.ImageLink>().associate { it.targetId to it.objectKey }
                }.getOrDefault(emptyMap())
                val reactions = runCatching { loadReactions(messages.map { it.id }) }.getOrDefault(emptyMap())
                if (mutableState.value.activeConversationId != conversationId) return@launch
                mutableState.value = mutableState.value.copy(loadingMessages = false, messages = messages, imageLinks = links,
                    voiceLinks = voiceLinks, reactions = reactions, privacy = privacy, cachedMessages = false)
                val safe = messages.filter { privacy[it.id]?.let { p -> !p.viewOnce && p.expiresAt == null } == true && it.deletedAt == null }
                val ids = safe.map { it.id }.toSet()
                withContext(Dispatchers.IO) {
                    offline.write(account, "chat:$conversationId", CachedChat(safe, links.filterKeys { it in ids }, privacy.filterKeys { it in ids }))
                }
                viewModelScope.launch { images.prefetch(links.filterKeys { it in ids }.values) }
                messages.lastOrNull()?.let { last ->
                    supabase.postgrest.rpc("mark_conversation_read", buildJsonObject {
                        put("target_conversation", conversationId); put("message_id", last.id)
                    })
                }
                runCatching { supabase.postgrest.rpc("ack_chat_delivery", buildJsonObject {
                    put("target_conversation", conversationId)
                }) }
                refreshReceipts(conversationId)
            } catch (error: Exception) {
                if (mutableState.value.activeConversationId == conversationId)
                    mutableState.value = mutableState.value.copy(loadingMessages = false, error = if (mutableState.value.cachedMessages) null else error.userMessage("Could not load conversation."))
            }
        }
    }

    private fun loadMembers(conversationId: String) {
        viewModelScope.launch {
            try {
                val members = supabase.postgrest.rpc("get_conversation_members", buildJsonObject { put("target_conversation", conversationId) })
                    .decodeList<ConversationMember>()
                if (mutableState.value.activeConversationId == conversationId)
                    mutableState.value = mutableState.value.copy(members = members)
            } catch (_: Exception) { }
        }
    }

    private fun startRealtime(conversationId: String) {
        realtimeCollector?.cancel()
        typingCollector?.cancel()
        presenceCollector?.cancel()
        realtimeChannel?.let { channel -> cleanupScope.launch { runCatching { supabase.realtime.removeChannel(channel) } } }
        val channel = supabase.channel("conversation:$conversationId:${UUID.randomUUID()}") { isPrivate = true }
        realtimeChannel = channel
        val changes = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"
            filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        val typingEvents = channel.broadcastFlow<TypingEvent>(event = "typing")
        val presenceEvents = channel.presenceDataFlow<PresenceState>()
        val currentMemberId = userId ?: supabase.auth.currentSessionOrNull()?.user?.id
        typingCollector = viewModelScope.launch {
            try {
                typingEvents.collect { event ->
                    if (event.memberId == currentMemberId) return@collect
                    typingTimeouts.remove(event.memberId)?.cancel()
                    if (event.isTyping) {
                        mutableState.value = mutableState.value.copy(typingMemberIds = mutableState.value.typingMemberIds + event.memberId)
                        typingTimeouts[event.memberId] = viewModelScope.launch {
                            delay(5000)
                            mutableState.value = mutableState.value.copy(typingMemberIds = mutableState.value.typingMemberIds - event.memberId)
                            typingTimeouts.remove(event.memberId)
                        }
                    } else {
                        mutableState.value = mutableState.value.copy(typingMemberIds = mutableState.value.typingMemberIds - event.memberId)
                    }
                }
            } catch (_: Exception) {
                if (mutableState.value.activeConversationId == conversationId) {
                    mutableState.value = mutableState.value.copy(typingMemberIds = emptySet())
                }
            }
        }
        presenceCollector = viewModelScope.launch {
            try {
                presenceEvents.collect { presences ->
                    if (mutableState.value.activeConversationId == conversationId) {
                        mutableState.value = mutableState.value.copy(onlineMemberIds = presences.map { it.memberId }.toSet())
                    }
                }
            } catch (_: Exception) {
                if (mutableState.value.activeConversationId == conversationId) {
                    mutableState.value = mutableState.value.copy(onlineMemberIds = emptySet())
                }
            }
        }
        realtimeCollector = viewModelScope.launch {
            try {
                channel.subscribe(blockUntilSubscribed = true)
                currentMemberId?.let { channel.track(PresenceState(it)) }
                changes.collect { if (mutableState.value.activeConversationId == conversationId) loadMessages(conversationId) }
            } catch (error: Exception) {
                typingCollector?.cancel()
                presenceCollector?.cancel()
                if (mutableState.value.activeConversationId == conversationId) {
                    mutableState.value = mutableState.value.copy(error = "Realtime disconnected. Refresh to retry.")
                }
            }
        }
    }

    override fun onCleared() {
        peopleSearchJob?.cancel()
        realtimeCollector?.cancel()
        typingCollector?.cancel()
        presenceCollector?.cancel()
        typingStopJob?.cancel()
        typingTimeouts.values.forEach { it.cancel() }
        realtimeChannel?.let { channel -> cleanupScope.launch { runCatching { supabase.realtime.removeChannel(channel) }; cleanupScope.cancel() } }
        super.onCleared()
    }
}
