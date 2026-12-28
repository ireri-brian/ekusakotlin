package org.ekusa.ekusapp.feature.membership

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MemberProfile(
    @SerialName("avatar_object_key") val avatarObjectKey: String? = null,
    @SerialName("cover_object_key") val coverObjectKey: String? = null,
    val id: String,
    val username: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("course_department") val courseDepartment: String,
    @SerialName("study_year") val studyYear: Int,
    val bio: String = "",
    val visibility: String = "public",
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("follow_state") val followState: String? = null,
    @SerialName("is_self") val isSelf: Boolean = false,
)
