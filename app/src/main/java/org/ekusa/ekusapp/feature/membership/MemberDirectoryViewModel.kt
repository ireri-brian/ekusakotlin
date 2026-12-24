package org.ekusa.ekusapp.feature.membership

import org.ekusa.ekusapp.core.network.userMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject

data class DirectoryUiState(
    val query: String = "",
    val loading: Boolean = false,
    val members: List<MemberProfile> = emptyList(),
    val blockedMemberIds: Set<String> = emptySet(),
    val error: String? = null,
)

@Serializable
private data class FollowChange(
    @SerialName("follower_id") val followerId: String,
    @SerialName("followed_id") val followedId: String,
    val state: String,
)

@Serializable
private data class BlockedMemberRow(
    @SerialName("blocked_member_id") val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String = "",
)

@HiltViewModel
class MemberDirectoryViewModel @Inject constructor(private val supabase: SupabaseClient, private val offline: org.ekusa.ekusapp.core.data.OfflineCache) : ViewModel() {
    private val mutableState = MutableStateFlow(DirectoryUiState())
    val state: StateFlow<DirectoryUiState> = mutableState.asStateFlow()
    private var searchJob: Job? = null

    init { refreshBlockedMembers() }

    private fun refreshBlockedMembers() {
        viewModelScope.launch {
            if (!offline.isOnline()) return@launch
            try {
                val rows = supabase.postgrest.rpc("get_my_blocked_members").decodeList<BlockedMemberRow>()
                mutableState.value = mutableState.value.copy(
                    blockedMemberIds = rows.mapTo(linkedSetOf(), BlockedMemberRow::id),
                    error = null,
                )
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not load blocked members."))
            }
        }
    }

    fun retry() {
        refreshBlockedMembers()
        val query = mutableState.value.query
        if (query.trim().length >= 2) search(query)
    }

    fun search(query: String) {
        mutableState.value = mutableState.value.copy(query = query, error = null)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.trim().length < 2) {
                mutableState.value = mutableState.value.copy(loading = false, members = emptyList())
                return@launch
            }
            delay(300)
            val account = supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
            val key = "directory:" + query.trim().lowercase()
            offline.read<List<MemberProfile>>(account, key)?.let {
                mutableState.value = mutableState.value.copy(members = it, loading = false)
            }
            if (!offline.isOnline()) {
                if (mutableState.value.members.isEmpty()) mutableState.value = mutableState.value.copy(
                    loading = false, error = "Connect to the internet to search for members.")
                return@launch
            }
            mutableState.value = mutableState.value.copy(loading = true)
            try {
                val result = supabase.postgrest.rpc(
                    "search_member_directory",
                    buildJsonObject {
                        put("search_text", query.trim())
                        put("page_size", 40)
                    },
                ).decodeList<MemberProfile>()
                mutableState.value = mutableState.value.copy(loading = false, members = result, error = null)
                offline.write(account, key, result)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = error.userMessage("Could not load members."))
            }
        }
    }

    fun toggleFollow(member: MemberProfile) {
        val me = supabase.auth.currentSessionOrNull()?.user?.id ?: return
        viewModelScope.launch {
            try {
                if (member.followState != null) {
                    supabase.from("follows").delete { filter { eq("follower_id", me); eq("followed_id", member.id) } }
                } else {
                    supabase.from("follows").insert(FollowChange(me, member.id, if (member.visibility == "private") "pending" else "accepted"))
                }
                val next = if (member.followState == null) if (member.visibility == "private") "pending" else "accepted" else null
                mutableState.value = mutableState.value.copy(members = mutableState.value.members.map { if (it.id == member.id) it.copy(followState = next) else it })
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not update follow status."))
            }
        }
    }

    fun toggleBlock(member: MemberProfile) {
        if (member.isSelf) return
        val currentlyBlocked = member.id in mutableState.value.blockedMemberIds
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc(
                    if (currentlyBlocked) "unblock_member" else "block_member",
                    buildJsonObject { put("target_member", member.id) },
                )
                val blocked = mutableState.value.blockedMemberIds.toMutableSet()
                if (currentlyBlocked) blocked.remove(member.id) else blocked.add(member.id)
                mutableState.value = mutableState.value.copy(blockedMemberIds = blocked, error = null)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not update block status."))
            }
        }
    }
}
