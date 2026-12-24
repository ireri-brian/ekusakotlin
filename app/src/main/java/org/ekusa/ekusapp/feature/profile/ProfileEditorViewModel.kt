package org.ekusa.ekusapp.feature.profile

import org.ekusa.ekusapp.core.network.userMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.from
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

data class ProfileEditorState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val profile: MemberProfile? = null,
    val followRequests: List<MemberProfile> = emptyList(),
    val error: String? = null,
    val saved: Boolean = false,
)

@Serializable
private data class ProfileChanges(
    @SerialName("full_name") val fullName: String,
    val username: String,
    val bio: String,
    val visibility: String,
)

@HiltViewModel
class ProfileEditorViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore) : ViewModel() {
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
                mutableState.value = mutableState.value.copy(saving = false, saved = true, profile = mutableState.value.profile?.copy(avatarObjectKey = key))
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not update your photo."))
            }
        }
    }

    fun load(id: String) {
        if (id.isBlank() || (memberId == id && mutableState.value.profile != null)) return
        memberId = id
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                val profile = supabase.from("profiles").select {
                    filter { eq("id", id) }
                }.decodeSingle<MemberProfile>()
                val requests = supabase.postgrest.rpc("get_follow_requests").decodeList<MemberProfile>()
                mutableState.value = ProfileEditorState(loading = false, profile = profile, followRequests = requests)
            } catch (error: Exception) {
                mutableState.value = ProfileEditorState(loading = false, error = error.userMessage("Could not load your profile."))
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
