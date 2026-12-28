package org.ekusa.ekusapp.feature.announcements

import org.ekusa.ekusapp.core.network.userMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject
import android.net.Uri
import org.ekusa.ekusapp.core.media.ImageStore
import org.ekusa.ekusapp.core.data.CommunityCache

data class AnnouncementState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val announcements: List<Announcement> = emptyList(),
    val imageLinks: Map<String, String> = emptyMap(),
    val permissions: AnnouncementPermissions = AnnouncementPermissions(false, false, false),
    val selectedId: String? = null,
    val comments: List<AnnouncementComment> = emptyList(),
    val readers: List<AnnouncementReader> = emptyList(),
    val error: String? = null,
    val info: String? = null,
    val cached: Boolean = false,
)

@HiltViewModel
class AnnouncementViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore, private val cache: CommunityCache) : ViewModel() {
    private val mutableState = MutableStateFlow(AnnouncementState())
    val state: StateFlow<AnnouncementState> = mutableState.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val user = supabase.auth.currentSessionOrNull()?.user?.id ?: cache.offline.activeUser()
            if (mutableState.value.announcements.isEmpty()) {
                withContext(Dispatchers.IO) { cache.read<List<Announcement>>(user, "announcements") }?.let {
                    mutableState.value = mutableState.value.copy(announcements = it, cached = true,
                        imageLinks = withContext(Dispatchers.IO) { cache.read<Map<String, String>>(user, "announcement_images") }.orEmpty())
                }
            }
            if (!cache.offline.isOnline()) {
                mutableState.value = mutableState.value.copy(loading = false,
                    error = if (mutableState.value.cached) null else "Connect to the internet to load announcements.")
                return@launch
            }
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val permissions = supabase.postgrest.rpc("get_announcement_permissions").decodeSingle<AnnouncementPermissions>()
                val items = supabase.postgrest.rpc("get_announcements").decodeList<Announcement>()
                val links = images.links("announcement", items.map { it.id })
                mutableState.value = mutableState.value.copy(loading = false, permissions = permissions, announcements = items, imageLinks = links, cached = false)
                withContext(Dispatchers.IO) { cache.write(user, "announcements", items.filter { it.publishedAt != null }) }
                withContext(Dispatchers.IO) { cache.write(user, "announcement_images", links.filterKeys { id -> items.any { it.id == id && it.publishedAt != null } }) }
                viewModelScope.launch { images.prefetch(links.values) }
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false,
                    error = if (mutableState.value.cached) null else error.userMessage("Could not load announcements."))
            }
        }
    }

    fun publish(title: String, body: String, category: String, scheduledText: String, eventText: String, location: String, photo: Uri? = null) {
        val schedule = parseInstant(scheduledText)
        val event = parseInstant(eventText)
        if (title.trim().length !in 3..150 || body.trim().isEmpty() || body.length > 12000 || (scheduledText.isNotBlank() && schedule == null) || (eventText.isNotBlank() && event == null)) {
            mutableState.value = mutableState.value.copy(error = "Check the title, body, and ISO-8601 UTC schedule/event times.")
            return
        }
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                val key = photo?.let { images.upload(it) }
                supabase.postgrest.rpc(if (key == null) "create_announcement" else "create_image_announcement", buildJsonObject {
                    put("announcement_title", title.trim())
                    put("announcement_body", body.trim())
                    put("category_code", category)
                    if (schedule == null) put("schedule_time", JsonNull) else put("schedule_time", schedule)
                    if (event == null) put("event_time", JsonNull) else put("event_time", event)
                    put("location_text", location.trim())
                    if (key != null) put("image_key", key)
                })
                mutableState.value = mutableState.value.copy(saving = false, info = "Announcement submitted.")
                refresh()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not publish announcement."))
            }
        }
    }

    fun markRead(item: Announcement) {
        if (item.viewerHasRead) return
        val member = supabase.auth.currentSessionOrNull()?.user?.id ?: return
        viewModelScope.launch {
            try {
                supabase.from("announcement_views").insert(AnnouncementView(item.id, member))
                mutableState.value = mutableState.value.copy(announcements = mutableState.value.announcements.map { if (it.id == item.id) it.copy(viewerHasRead = true) else it })
            } catch (_: Exception) {
                // A duplicate view row is expected when a member opens the same announcement again.
            }
        }
    }

    fun remove(item: Announcement) = viewModelScope.launch {
        try {
            supabase.postgrest.rpc("remove_announcement", buildJsonObject {
                put("target_id", item.id); put("removal_note", "Removed by an administrator")
            })
            cache.invalidate()
            mutableState.value = mutableState.value.copy(
                announcements = mutableState.value.announcements.filterNot { it.id == item.id },
                info = "Announcement removed.", error = null,
            )
            refresh()
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(error = error.userMessage("Could not remove announcement."))
        }
    }

    fun loadComments(item: Announcement) {
        mutableState.value = mutableState.value.copy(selectedId = item.id, comments = emptyList(), readers = emptyList())
        viewModelScope.launch {
            try {
                val comments = supabase.from("announcement_comments").select {
                    filter { eq("announcement_id", item.id) }
                    order("created_at", Order.ASCENDING)
                    limit(100)
                }.decodeList<AnnouncementComment>()
                mutableState.value = mutableState.value.copy(comments = comments)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not load comments."))
            }
        }
    }

    fun comment(item: Announcement, body: String) {
        val member = supabase.auth.currentSessionOrNull()?.user?.id ?: return
        val text = body.trim()
        if (text.isEmpty() || text.length > 1000) return
        viewModelScope.launch {
            try {
                supabase.from("announcement_comments").insert(NewAnnouncementComment(item.id, member, text))
                loadComments(item)
                refresh()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not post comment."))
            }
        }
    }

    fun togglePinned(item: Announcement) {
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc("set_announcement_pinned", buildJsonObject {
                    put("target_id", item.id); put("should_pin", item.pinnedAt == null)
                })
                refresh()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not update pin."))
            }
        }
    }

    fun setArchived(item: Announcement, archived: Boolean) {
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc("set_announcement_archived", buildJsonObject {
                    put("target_id", item.id); put("should_archive", archived)
                })
                cache.invalidate()
                mutableState.value = mutableState.value.copy(info = if (archived) "Announcement archived." else "Announcement restored.", error = null)
                refresh()
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not update announcement."))
            }
        }
    }

    fun loadReaders(item: Announcement) {
        viewModelScope.launch {
            try {
                val readers = supabase.postgrest.rpc("get_announcement_readership", buildJsonObject { put("target_id", item.id) }).decodeList<AnnouncementReader>()
                mutableState.value = mutableState.value.copy(selectedId = item.id, readers = readers)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not load readership."))
            }
        }
    }

    private fun parseInstant(value: String): String? = if (value.isBlank()) null else runCatching { Instant.parse(value.trim()).toString() }.getOrNull()
}
