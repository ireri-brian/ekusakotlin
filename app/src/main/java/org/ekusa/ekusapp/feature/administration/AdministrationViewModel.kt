package org.ekusa.ekusapp.feature.administration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

data class AdministrationState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val capabilities: AdminCapabilities = AdminCapabilities(),
    val searchText: String = "",
    val searching: Boolean = false,
    val members: List<AdminMember> = emptyList(),
    val positions: List<AdminPosition> = emptyList(),
    val permissions: List<AdminPermission> = emptyList(),
    val auditEntries: List<AdminAuditEntry> = emptyList(),
    val error: String? = null,
    val info: String? = null,
)

@HiltViewModel
class AdministrationViewModel @Inject constructor(
    private val supabase: SupabaseClient,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdministrationState())
    val state: StateFlow<AdministrationState> = mutableState.asStateFlow()
    private var searchJob: Job? = null

    fun refresh(resetForAccount: Boolean = false) {
        viewModelScope.launch {
            mutableState.value = if (resetForAccount) AdministrationState(loading = true)
                else mutableState.value.copy(loading = true, error = null)
            try {
                loadAdministrationData()
                mutableState.value = mutableState.value.copy(loading = false)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = error.message ?: "Could not load administration data.")
            }
        }
    }

    private suspend fun loadAdministrationData() {
        val capabilities = supabase.postgrest.rpc("get_my_admin_capabilities").decodeSingle<AdminCapabilities>()
        var positions = mutableState.value.positions
        var permissions = mutableState.value.permissions
        var auditEntries = mutableState.value.auditEntries
        if (capabilities.canManageRoles && capabilities.isSuperAdmin) {
            positions = supabase.postgrest.rpc("admin_list_positions").decodeList<AdminPosition>()
            permissions = supabase.postgrest.rpc("admin_get_permission_catalog").decodeList<AdminPermission>()
        } else {
            positions = emptyList()
            permissions = emptyList()
        }
        if (capabilities.canReadAudit) {
            auditEntries = supabase.postgrest.rpc("admin_get_audit_logs").decodeList<AdminAuditEntry>()
        } else {
            auditEntries = emptyList()
        }
        mutableState.value = mutableState.value.copy(capabilities = capabilities, positions = positions, permissions = permissions, auditEntries = auditEntries)
    }

    fun searchMembers(query: String) {
        mutableState.value = mutableState.value.copy(searchText = query, error = null)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.trim().length < 2) {
                mutableState.value = mutableState.value.copy(searching = false, members = emptyList())
                return@launch
            }
            delay(250)
            mutableState.value = mutableState.value.copy(searching = true)
            try {
                val results = search(query)
                mutableState.value = mutableState.value.copy(searching = false, members = results)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(searching = false, error = error.message ?: "Could not search members.")
            }
        }
    }

    private suspend fun search(query: String): List<AdminMember> = supabase.postgrest.rpc(
        "admin_search_members",
        buildJsonObject {
            put("search_text", query.trim())
            put("page_size", 40)
        },
    ).decodeList<AdminMember>()

    fun setVerified(member: AdminMember, verified: Boolean) = runAdminAction(
        if (verified) "Member account verified." else "Verification removed.",
    ) {
        supabase.postgrest.rpc("admin_set_member_verified", buildJsonObject {
            put("target_member", member.id)
            put("should_verify", verified)
        })
    }

    fun suspendMember(member: AdminMember, reason: String, days: Int) {
        if (reason.trim().length !in 10..500 || days !in 1..365) {
            mutableState.value = mutableState.value.copy(error = "Enter a reason of 10–500 characters and a duration from 1 to 365 days.")
            return
        }
        runAdminAction("Member suspended.") {
            supabase.postgrest.rpc("admin_suspend_member", buildJsonObject {
                put("target_member", member.id)
                put("reason_text", reason.trim())
                put("duration_days", days)
            })
        }
    }

    fun liftSuspension(member: AdminMember) {
        val suspensionId = member.suspensionId ?: return
        runAdminAction("Member suspension lifted.") {
            supabase.postgrest.rpc("admin_lift_member_suspension", buildJsonObject { put("target_suspension", suspensionId) })
        }
    }

    fun setAdminRole(member: AdminMember, assigned: Boolean) = runAdminAction(
        if (assigned) "Administrator role assigned." else "Administrator role removed.",
    ) {
        supabase.postgrest.rpc("admin_set_member_role", buildJsonObject {
            put("target_member", member.id)
            put("role_code", "admin")
            put("should_assign", assigned)
        })
    }

    fun setMemberPermission(member: AdminMember, permission: AdminPermission, granted: Boolean) = runAdminAction(
        if (granted) "Individual permission granted." else "Individual permission removed.",
    ) {
        supabase.postgrest.rpc("admin_set_member_permission", buildJsonObject {
            put("target_member", member.id)
            put("permission_code", permission.code)
            put("should_grant", granted)
            put("expires_in_days", JsonNull)
        })
    }

    fun savePosition(position: AdminPosition?, name: String, description: String, active: Boolean) {
        if (name.trim().length !in 3..100 || description.length > 500) {
            mutableState.value = mutableState.value.copy(error = "Position name must be 3–100 characters and description at most 500.")
            return
        }
        runAdminAction(if (position == null) "Official position created." else "Official position updated.") {
            supabase.postgrest.rpc("admin_save_official_position", buildJsonObject {
                put("target_position", position?.id?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
                put("position_name", name.trim())
                put("position_description", description.trim())
                put("position_active", active)
            })
        }
    }

    fun setPositionPermission(position: AdminPosition, permission: AdminPermission, granted: Boolean) = runAdminAction(
        if (granted) "Position permission granted." else "Position permission removed.",
    ) {
        supabase.postgrest.rpc("admin_set_position_permission", buildJsonObject {
            put("target_position", position.id)
            put("permission_code", permission.code)
            put("should_grant", granted)
        })
    }

    fun setMemberPosition(member: AdminMember, position: AdminPosition, assigned: Boolean) = runAdminAction(
        if (assigned) "Official position assigned." else "Official position removed.",
    ) {
        supabase.postgrest.rpc("admin_set_member_position", buildJsonObject {
            put("target_member", member.id)
            put("target_position", position.id)
            put("should_assign", assigned)
        })
    }

    private fun runAdminAction(successMessage: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                action()
                loadAdministrationData()
                val currentQuery = mutableState.value.searchText
                val members = if (currentQuery.trim().length >= 2) search(currentQuery) else emptyList()
                mutableState.value = mutableState.value.copy(saving = false, members = members, info = successMessage)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.message ?: "The administration action failed.")
            }
        }
    }
}
