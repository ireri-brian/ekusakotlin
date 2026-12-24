package org.ekusa.ekusapp.feature.posts

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeedPost(
    @SerialName("post_id") val id: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    val visibility: String,
    @SerialName("comment_policy") val commentPolicy: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("full_name") val fullName: String,
    val username: String,
    @SerialName("is_verified") val isVerified: Boolean,
    @SerialName("like_count") val likeCount: Long,
    @SerialName("comment_count") val commentCount: Long,
    @SerialName("viewer_liked") val viewerLiked: Boolean,
    @SerialName("viewer_bookmarked") val viewerBookmarked: Boolean,
    @SerialName("moderation_state") val moderationState: String = "visible",
)

@Serializable
data class MemberAppeal(
    @SerialName("appeal_id") val id: String,
    @SerialName("post_id") val postId: String? = null,
    @SerialName("suspension_id") val suspensionId: String? = null,
    val reason: String,
    val state: String,
    @SerialName("submitted_at") val submittedAt: String,
    @SerialName("resolution_note") val resolutionNote: String? = null,
)

@Serializable
data class NewPost(
    @SerialName("author_id") val authorId: String,
    val body: String,
    val visibility: String,
    @SerialName("comment_policy") val commentPolicy: String,
)

@Serializable
data class NewComment(
    @SerialName("post_id") val postId: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
)

@Serializable
data class PostComment(
    @SerialName("comment_id") val id: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("author_name") val authorName: String,
    @SerialName("author_username") val authorUsername: String,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("like_count") val likeCount: Long = 0,
    @SerialName("viewer_liked") val viewerLiked: Boolean = false,
)

@Serializable
data class PostPhoto(@SerialName("post_id") val postId: String, @SerialName("object_key") val key: String, @SerialName("photo_index") val position: Int)

@Serializable
data class SavedCollection(val id: String, val name: String)

@Serializable
data class CommunityResult(val kind: String, @SerialName("result_id") val id: String, val title: String, val subtitle: String)
