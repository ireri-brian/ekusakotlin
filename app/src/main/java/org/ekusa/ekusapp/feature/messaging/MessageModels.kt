package org.ekusa.ekusapp.feature.messaging

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MessagePrivacy(
    val id: String,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("view_once") val viewOnce: Boolean = false,
    val opened: Boolean = false,
)

@Serializable
data class ConversationSummary(
    @SerialName("conversation_id") val id: String,
    val kind: String,
    val title: String? = null,
    @SerialName("avatar_object_key") val avatarObjectKey: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("latest_body") val latestBody: String? = null,
    @SerialName("other_member_id") val otherMemberId: String? = null,
    @SerialName("other_name") val otherName: String = "",
    @SerialName("other_username") val otherUsername: String = "",
    @SerialName("unread_count") val unreadCount: Long = 0,
    @SerialName("member_count") val memberCount: Long = 0,
)

@Serializable
data class ConversationMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val kind: String,
    val body: String,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("sent_at") val sentAt: String,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("deleted_for_everyone_at") val deletedAt: String? = null,
    @SerialName("sender_name") val senderName: String,
    @SerialName("sender_username") val senderUsername: String,
)

@Serializable
data class NewMessage(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    val kind: String = "text",
    @SerialName("reply_to") val replyTo: String? = null,
)

@Serializable
data class ConversationMember(
    @SerialName("member_id") val memberId: String,
    @SerialName("full_name") val fullName: String,
    val username: String,
    val role: String,
    @SerialName("joined_at") val joinedAt: String,
    @SerialName("last_read_message_id") val lastReadMessageId: String? = null,
)

@Serializable
data class ReactionRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("member_id") val memberId: String,
    val reaction: String,
)

@Serializable
data class DirectReceipt(
    @SerialName("message_id") val messageId: String,
    val receipt: String,
)
