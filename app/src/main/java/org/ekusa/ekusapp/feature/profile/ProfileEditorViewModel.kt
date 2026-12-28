package org.ekusa.ekusapp.feature.profile

import org.ekusa.ekusapp.core.network.userMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import org.ekusa.ekusapp.feature.membership.MemberProfile
import org.ekusa.ekusapp.core.media.ImageStore
import android.net.Uri
import kotlinx.serialization.json.JsonPrimitive

data class ProfileEditorState(
    val loading: Boolean = true,
    val cached: Boolean = false,
    val saving: Boolean = false,
    val profile: MemberProfile? = null,
    val followRequests: List<MemberProfile> = emptyList(),
    val posts: List<ProfilePost> = emptyList(),
    val postImages: Map<String, String> = emptyMap(),
    val stats: ProfileStats? = null,
    val highlights: Set<String> = emptySet(),
    val error: String? = null,
    val saved: Boolean = false,
)

@Serializable
data class ProfileStats(val followers: Long, val following: Long, val posts: Long)

@Serializable
private data class HighlightRow(@SerialName("post_id") val postId: String)

@Serializable
data class ProfilePost(val id: String, val body: String, val visibility: String = "public")

@Serializable
private data class CachedProfile(
    val profile: MemberProfile,
    val posts: List<ProfilePost>,
    val images: Map<String, String>,
    val stats: ProfileStats?,
    val highlights: Set<String>,
)

@Serializable
private data class ProfileChanges(
    @SerialName("full_name") val fullName: String,
    val username: String,
    val bio: String,
    val visibility: String,
)

@HiltViewModel
class ProfileEditorViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore, private val offline: org.ekusa.ekusapp.core.data.OfflineCache) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileEditorState())
    val state: StateFlow<ProfileEditorState> = mutableState.asStateFlow()
    private var memberId: String? = null

    fun updatePhoto(uri: Uri) {
        val id = memberId ?: return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, saved = false)
            try {
                val key = images.upload(uri)
                supabase.from("profiles").update(buildJsonObject { put("avatar_object_key", key) }) { filter { eq("id", id) } }
                offline.remove(id, "profile:$id")
                mutableState.value = mutableState.value.copy(saving = false, saved = true, profile = mutableState.value.profile?.copy(avatarObjectKey = key))
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not update your photo."))
            }
        }
    }

    fun updateCoverPhoto(uri: Uri) {
        val id = memberId ?: return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, saved = false)
            try {
                val key = images.upload(uri)
                supabase.from("profiles").update(buildJsonObject { put("cover_object_key", key) }) { filter { eq("id", id) } }
                offline.remove(id, "profile:$id")
                mutableState.value = mutableState.value.copy(saving = false, saved = true,
                    profile = mutableState.value.profile?.copy(coverObjectKey = key))
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not update your cover photo."))
            }
        }
    }

    fun load(id: String, force: Boolean = false) {
        if (id.isBlank() || (!force && memberId == id && mutableState.value.profile != null)) return
        memberId = id
        viewModelScope.launch {
            val account = supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
            if (account == id && mutableState.value.profile == null) {
                offline.read<CachedProfile>(account, "profile:$id")?.let {
                    mutableState.value = ProfileEditorState(loading = false, cached = true, profile = it.profile,
                        posts = it.posts, postImages = it.images, stats = it.stats, highlights = it.highlights)
                }
            }
            if (!offline.isOnline()) {
                mutableState.value = mutableState.value.copy(loading = false,
                    error = if (mutableState.value.cached) null else "Connect to the internet to load your profile.")
                return@launch
            }
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val profile = supabase.from("profiles").select {
                    filter { eq("id", id) }
                }.decodeSingle<MemberProfile>()
                val requests = supabase.postgrest.rpc("get_follow_requests").decodeList<MemberProfile>()
                mutableState.value = ProfileEditorState(loading = false, profile = profile, followRequests = requests)
                runCatching {
                    val stats = supabase.postgrest.rpc("my_profile_stats").decodeSingle<ProfileStats>()
                    val highlights = supabase.from("profile_highlights").select(Columns.list("post_id")) {
                        filter { eq("member_id", id) }
                    }.decodeList<HighlightRow>().map { it.postId }.toSet()
                    mutableState.value = mutableState.value.copy(stats = stats, highlights = highlights)
                }
                runCatching {
                    val posts = supabase.from("posts").select(Columns.list("id", "body", "visibility")) {
                        filter { eq("author_id", id) }
                        order("created_at", Order.DESCENDING)
                        limit(100)
                    }.decodeList<ProfilePost>()
                    val links = images.links("post", posts.map { it.id })
                    mutableState.value = mutableState.value.copy(posts = posts, postImages = links)
                }
                val snapshot = mutableState.value
                if (account == id) offline.write(account, "profile:$id",
                    CachedProfile(profile, snapshot.posts, snapshot.postImages, snapshot.stats, snapshot.highlights))
            } catch (error: Exception) {
                if (mutableState.value.cached) {
                    mutableState.value = mutableState.value.copy(loading = false)
                    return@launch
                }
                mutableState.value = ProfileEditorState(loading = false, error = error.userMessage("Could not load your profile."))
            }
        }
    }

    fun toggleHighlight(postId: String) {
        val me = memberId ?: return
        viewModelScope.launch {
            try {
                val exists = postId in mutableState.value.highlights
                if (exists) supabase.from("profile_highlights").delete { filter { eq("member_id", me); eq("post_id", postId) } }
                else supabase.from("profile_highlights").insert(buildJsonObject { put("member_id", me); put("post_id", postId) })
                offline.remove(me, "profile:$me")
                mutableState.value = mutableState.value.copy(highlights = if (exists) mutableState.value.highlights - postId else mutableState.value.highlights + postId)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not update highlights."))
            }
        }
    }

    fun changePostVisibility(postId: String, visibility: String) {
        val me = memberId ?: return
        if (visibility !in setOf("public", "followers")) return
        viewModelScope.launch {
            try {
                supabase.from("posts").update(buildJsonObject { put("visibility", JsonPrimitive(visibility)) }) {
                    filter { eq("id", postId); eq("author_id", me) }
                }
                offline.remove(me, "profile:$me")
                mutableState.value = mutableState.value.copy(posts = mutableState.value.posts.map {
                    if (it.id == postId) it.copy(visibility = visibility) else it
                }, error = null)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not update post privacy."))
            }
        }
    }

    fun deletePost(postId: String) {
        val me = memberId ?: return
        viewModelScope.launch {
            try {
                supabase.from("posts").delete { filter { eq("id", postId); eq("author_id", me) } }
                offline.remove(me, "profile:$me")
                mutableState.value = mutableState.value.copy(
                    posts = mutableState.value.posts.filterNot { it.id == postId },
                    postImages = mutableState.value.postImages - postId,
                    highlights = mutableState.value.highlights - postId,
                    stats = mutableState.value.stats?.let { it.copy(posts = (it.posts - 1).coerceAtLeast(0)) },
                    error = null,
                )
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not delete post."))
            }
        }
    }

    fun respondToRequest(request: MemberProfile, accept: Boolean) {
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc(
                    "respond_follow_request",
                    buildJsonObject { put("requester_id", request.id); put("accept_request", accept) },
                )
                mutableState.value = mutableState.value.copy(followRequests = mutableState.value.followRequests.filterNot { it.id == request.id })
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not respond to follow request."))
            }
        }
    }

    fun save(fullName: String, username: String, bio: String, visibility: String) {
        val id = memberId ?: return
        val cleanUsername = username.trim().lowercase()
        val old = mutableState.value.profile ?: return
        if (fullName.trim().length !in 2..100 || !cleanUsername.matches(Regex("^[a-z0-9_]{3,30}$")) || bio.length > 500) {
            mutableState.value = mutableState.value.copy(saved = false, error = "Check your name, username, and bio. Username uses 3–30 letters, numbers, or underscores.")
            return
        }
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, saved = false)
            try {
                supabase.from("profiles").update(ProfileChanges(fullName.trim(), cleanUsername, bio.trim(), visibility)) {
                    filter { eq("id", id) }
                }
                offline.remove(id, "profile:$id")
                mutableState.value = mutableState.value.copy(
                    saving = false,
                    saved = true,
                    profile = old.copy(fullName = fullName.trim(), username = cleanUsername, bio = bio.trim(), visibility = visibility),
                )
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not save profile."))
            }
        }
    }
}
