package org.ekusa.ekusapp.feature.notifications

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationEntry(
    val id: String,
    val kind: String,
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("resource_type") val resourceType: String? = null,
    @SerialName("resource_id") val resourceId: String? = null,
    val title: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null,
)

@Serializable
data class NotificationPreferences(
    @SerialName("push_enabled") val pushEnabled: Boolean = true,
    @SerialName("announcements_enabled") val announcementsEnabled: Boolean = true,
    @SerialName("social_enabled") val socialEnabled: Boolean = true,
    @SerialName("messages_enabled") val messagesEnabled: Boolean = true,
    @SerialName("system_enabled") val systemEnabled: Boolean = true,
    @SerialName("quiet_hours_enabled") val quietHoursEnabled: Boolean = false,
    @SerialName("quiet_start") val quietStart: String = "22:00:00",
    @SerialName("quiet_end") val quietEnd: String = "07:00:00",
    @SerialName("timezone_name") val timezoneName: String = "Africa/Nairobi",
)
