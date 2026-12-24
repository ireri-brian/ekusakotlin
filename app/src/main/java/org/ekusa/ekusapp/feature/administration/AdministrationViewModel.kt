package org.ekusa.ekusapp.feature.administration

import org.ekusa.ekusapp.core.network.userMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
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
    val reportQueue: List<ModerationReport> = emptyList(),
    val appealQueue: List<ModerationAppeal> = emptyList(),
    val reportThreshold: Int = 5,
    val activeSuspensionId: String? = null,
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
                mutableState.value = mutableState.value.copy(loading = false, error = error.userMessage("Could not load administration data."))
            }
        }
    }

    private suspend fun loadAdministrationData() {
        val capabilities = supabase.postgrest.rpc("get_my_admin_capabilities").decodeSingle<AdminCapabilities>()
        var positions = mutableState.value.positions
        var permissions = mutableState.value.permissions
        var auditEntries = mutableState.value.auditEntries
        var reportQueue = mutableState.value.reportQueue
        var appealQueue = mutableState.value.appealQueue
        var reportThreshold = mutableState.value.reportThreshold
        var activeSuspensionId: String? = null
        if (capabilities.isSuspended) {
            activeSuspensionId = supabase.postgrest.rpc("get_my_active_suspension").decodeList<ActiveSuspension>().firstOrNull()?.id
        }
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
        if (capabilities.canReviewReports) {
            reportQueue = supabase.postgrest.rpc("admin_get_report_queue").decodeList<ModerationReport>()
            appealQueue = supabase.postgrest.rpc("admin_get_appeal_queue").decodeList<ModerationAppeal>()
            reportThreshold = supabase.postgrest.rpc("get_moderation_report_threshold").decodeSingle<Int>()
        } else {
            reportQueue = emptyList()
            appealQueue = emptyList()
        }
        mutableState.value = mutableState.value.copy(
            capabilities = capabilities, positions = positions, permissions = permissions, auditEntries = auditEntries,
            reportQueue = reportQueue, appealQueue = appealQueue, reportThreshold = reportThreshold,
            activeSuspensionId = activeSuspensionId,
        )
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
                mutableState.value = mutableState.value.copy(searching = false, error = error.userMessage("Could not search members."))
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

    fun reviewPost(report: ModerationReport, decision: String) = runAdminAction("Post review saved.") {
        supabase.postgrest.rpc("admin_review_post", buildJsonObject {
            put("target_post", report.postId)
            put("decision_code", decision)
            put("review_note_text", "Reviewed by an EKUSA moderator")
        })
    }

    fun reviewAppeal(appeal: ModerationAppeal, approve: Boolean) = runAdminAction(
        if (approve) "Appeal approved." else "Appeal denied.",
    ) {
        supabase.postgrest.rpc("admin_review_appeal", buildJsonObject {
            put("target_appeal", appeal.id)
            put("should_approve", approve)
            put("resolution_note_text", if (approve) "Approved after moderator review" else "Denied after moderator review")
        })
    }

    fun saveReportThreshold(value: String) {
        val threshold = value.toIntOrNull()
        if (threshold == null || threshold !in 2..20) {
            mutableState.value = mutableState.value.copy(error = "Automatic hiding threshold must be between 2 and 20.")
            return
        }
        runAdminAction("Automatic hiding threshold updated.") {
            supabase.postgrest.rpc("set_moderation_report_threshold", buildJsonObject { put("new_threshold", threshold) })
        }
    }

    fun submitSuspensionAppeal(reason: String) {
        val suspensionId = mutableState.value.activeSuspensionId ?: return
        if (reason.trim().length !in 10..1000) {
            mutableState.value = mutableState.value.copy(error = "Appeal reason must be 10–1,000 characters.")
            return
        }
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                supabase.postgrest.rpc("submit_suspension_appeal", buildJsonObject {
                    put("target_suspension", suspensionId)
                    put("reason_text", reason.trim())
                })
                mutableState.value = mutableState.value.copy(saving = false, info = "Suspension appeal submitted for review.")
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not submit suspension appeal."))
            }
        }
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
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("The administration action failed."))
            }
        }
    }
}

@kotlinx.serialization.Serializable
private data class ActiveSuspension(
    @kotlinx.serialization.SerialName("suspension_id") val id: String,
    val reason: String = "",
    @kotlinx.serialization.SerialName("ends_at") val endsAt: String? = null,
)
