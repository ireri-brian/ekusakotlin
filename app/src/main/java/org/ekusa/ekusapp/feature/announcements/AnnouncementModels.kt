package org.ekusa.ekusapp.feature.announcements

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Announcement(
    val id: String,
    @SerialName("publisher_id") val publisherId: String,
    val category: String,
    val title: String,
    val body: String,
    @SerialName("event_starts_at") val eventStartsAt: String? = null,
    @SerialName("event_location") val eventLocation: String? = null,
    @SerialName("scheduled_for") val scheduledFor: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("pinned_at") val pinnedAt: String? = null,
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("comment_count") val commentCount: Long = 0,
    @SerialName("viewer_has_read") val viewerHasRead: Boolean = false,
)

@Serializable
data class AnnouncementComment(
    val id: String,
    @SerialName("announcement_id") val announcementId: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class NewAnnouncementComment(
    @SerialName("announcement_id") val announcementId: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
)

@Serializable
data class AnnouncementView(
    @SerialName("announcement_id") val announcementId: String,
    @SerialName("member_id") val memberId: String,
)

@Serializable
data class AnnouncementPermissions(
    @SerialName("can_publish") val canPublish: Boolean,
    @SerialName("can_pin") val canPin: Boolean,
    @SerialName("can_readership") val canReadership: Boolean,
)

@Serializable
data class AnnouncementReader(
    @SerialName("member_id") val memberId: String,
    val username: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("first_viewed_at") val firstViewedAt: String,
)
