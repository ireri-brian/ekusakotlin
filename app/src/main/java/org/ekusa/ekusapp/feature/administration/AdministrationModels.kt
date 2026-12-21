package org.ekusa.ekusapp.feature.administration

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AdminCapabilities(
    @SerialName("can_manage_members") val canManageMembers: Boolean = false,
    @SerialName("can_suspend_members") val canSuspendMembers: Boolean = false,
    @SerialName("can_verify_accounts") val canVerifyAccounts: Boolean = false,
    @SerialName("can_manage_roles") val canManageRoles: Boolean = false,
    @SerialName("can_read_audit") val canReadAudit: Boolean = false,
    @SerialName("is_super_admin") val isSuperAdmin: Boolean = false,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("suspension_reason") val suspensionReason: String? = null,
    @SerialName("suspension_ends_at") val suspensionEndsAt: String? = null,
) {
    val hasAdministrationAccess: Boolean
        get() = canManageMembers || canSuspendMembers || canVerifyAccounts || canManageRoles || canReadAudit
}

@Serializable
data class AdminMember(
    val id: String,
    val username: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("course_department") val courseDepartment: String,
    @SerialName("study_year") val studyYear: Int,
    @SerialName("is_verified") val isVerified: Boolean,
    @SerialName("role_codes") val roleCodes: List<String> = emptyList(),
    @SerialName("position_ids") val positionIds: List<String> = emptyList(),
    @SerialName("position_names") val positionNames: List<String> = emptyList(),
    @SerialName("direct_permission_codes") val directPermissionCodes: List<String> = emptyList(),
    @SerialName("suspension_id") val suspensionId: String? = null,
    @SerialName("suspension_reason") val suspensionReason: String? = null,
    @SerialName("suspension_ends_at") val suspensionEndsAt: String? = null,
)

@Serializable
data class AdminPosition(
    val id: String,
    val name: String,
    val description: String,
    val active: Boolean,
    @SerialName("permission_codes") val permissionCodes: List<String> = emptyList(),
)

@Serializable
data class AdminPermission(
    val code: String,
    val description: String,
)

@Serializable
data class AdminAuditEntry(
    val id: String,
    @SerialName("actor_name") val actorName: String,
    val action: String,
    @SerialName("resource_type") val resourceType: String,
    @SerialName("resource_id") val resourceId: String? = null,
    @SerialName("details_text") val detailsText: String,
    @SerialName("created_at") val createdAt: String,
)
