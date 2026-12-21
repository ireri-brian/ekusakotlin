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
    @SerialName("can_review_reports") val canReviewReports: Boolean = false,
    @SerialName("is_super_admin") val isSuperAdmin: Boolean = false,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("suspension_reason") val suspensionReason: String? = null,
    @SerialName("suspension_ends_at") val suspensionEndsAt: String? = null,
) {
    val hasAdministrationAccess: Boolean
        get() = canManageMembers || canSuspendMembers || canVerifyAccounts || canManageRoles || canReadAudit || canReviewReports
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

@Serializable
data class ModerationReport(
    @SerialName("report_id") val id: String,
    @SerialName("post_id") val postId: String,
    @SerialName("reporter_name") val reporterName: String,
    @SerialName("reporter_username") val reporterUsername: String,
    @SerialName("reason_code") val reasonCode: String,
    val explanation: String,
    @SerialName("report_created_at") val createdAt: String,
    @SerialName("post_author_id") val postAuthorId: String?,
    @SerialName("post_author_name") val postAuthorName: String,
    @SerialName("post_body") val postBody: String,
    @SerialName("moderation_state") val moderationState: String,
    @SerialName("open_report_count") val openReportCount: Long,
)

@Serializable
data class ModerationAppeal(
    @SerialName("appeal_id") val id: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("member_name") val memberName: String,
    @SerialName("member_username") val memberUsername: String,
    @SerialName("post_id") val postId: String? = null,
    @SerialName("suspension_id") val suspensionId: String? = null,
    val reason: String,
    @SerialName("submitted_at") val submittedAt: String,
    @SerialName("post_body") val postBody: String? = null,
    @SerialName("current_post_state") val currentPostState: String? = null,
    @SerialName("suspension_reason") val suspensionReason: String? = null,
)
