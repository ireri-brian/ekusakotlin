package org.ekusa.ekusapp.feature.posts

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import android.net.Uri
import org.ekusa.ekusapp.core.media.ImageStore
import org.ekusa.ekusapp.core.data.CommunityCache
import org.ekusa.ekusapp.feature.membership.MemberProfile

data class SocialFeedState(
    val composerProfile: MemberProfile? = null,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val saving: Boolean = false,
    val posts: List<FeedPost> = emptyList(),
    val imageLinks: Map<String, String> = emptyMap(),
    val photos: Map<String, List<String>> = emptyMap(),
    val comments: List<PostComment> = emptyList(),
    val myAppeals: List<MemberAppeal> = emptyList(),
    val loadingComments: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val cached: Boolean = false,
)

@Serializable
private data class LikeRow(@SerialName("post_id") val postId: String, @SerialName("member_id") val memberId: String)

@Serializable
private data class BookmarkRow(@SerialName("post_id") val postId: String, @SerialName("member_id") val memberId: String)

@Serializable
private data class RepostRow(@SerialName("post_id") val postId: String, @SerialName("member_id") val memberId: String)

@HiltViewModel
class SocialFeedViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore, private val cache: CommunityCache) : ViewModel() {
    private val mutableState = MutableStateFlow(SocialFeedState())
    val state: StateFlow<SocialFeedState> = mutableState.asStateFlow()
    private var userId: String? = null

    fun deleteOwnPost(post: FeedPost) = viewModelScope.launch {
        if (!isOwnPost(post)) return@launch
        try {
            supabase.from("posts").delete { filter { eq("id", post.id); eq("author_id", userId!!) } }
            cache.invalidate()
            mutableState.value = mutableState.value.copy(posts = mutableState.value.posts.filterNot { it.id == post.id }, info = "Post deleted.", error = null)
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(error = error.userMessage("Could not delete post."))
        }
    }

    init { refresh() }

    fun refresh(infoMessage: String? = null) {
        viewModelScope.launch {
            userId = supabase.auth.currentSessionOrNull()?.user?.id ?: cache.offline.activeUser()
            if (mutableState.value.posts.isEmpty()) {
                withContext(Dispatchers.IO) { cache.read<List<FeedPost>>(userId, "feed") }?.let {
                    mutableState.value = mutableState.value.copy(posts = it, cached = true, hasMore = false,
                        imageLinks = withContext(Dispatchers.IO) { cache.read<Map<String, String>>(userId, "feed_images") }.orEmpty(),
                        photos = withContext(Dispatchers.IO) { cache.read<Map<String, List<String>>>(userId, "feed_photos") }.orEmpty())
                }
            }
            if (!cache.offline.isOnline()) {
                mutableState.value = mutableState.value.copy(loading = false,
                    error = if (mutableState.value.cached) null else "Connect to the internet to load the feed.")
                return@launch
            }
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            try {
                userId = supabase.auth.currentSessionOrNull()?.user?.id ?: cache.offline.activeUser()
                val posts = supabase.postgrest.rpc("get_social_feed").decodeList<FeedPost>()
                val links = images.links("post", posts.map { it.id })
                val photos = runCatching { loadPhotos(posts.map { it.id }) }.getOrDefault(emptyMap())
                mutableState.value = mutableState.value.copy(loading = false, loadingMore = false, hasMore = posts.size == 25, posts = posts, imageLinks = links, photos = photos, info = infoMessage, cached = false)
                withContext(Dispatchers.IO) { cache.write(userId, "feed", posts.filter { it.moderationState == "visible" }) }
                withContext(Dispatchers.IO) { cache.write(userId, "feed_images", links.filterKeys { id -> posts.any { it.id == id && it.moderationState == "visible" } }) }
                withContext(Dispatchers.IO) { cache.write(userId, "feed_photos", photos.filterKeys { id -> posts.any { it.id == id && it.moderationState == "visible" } }) }
                viewModelScope.launch { images.prefetch(links.values + photos.values.flatten()) }
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false,
                    error = if (mutableState.value.cached) null else error.userMessage("Could not load the feed."))
            }
        }
    }

    private suspend fun loadPhotos(ids: List<String>): Map<String, List<String>> {
        if (ids.isEmpty()) return emptyMap()
        return supabase.postgrest.rpc("get_post_photos", buildJsonObject {
            put("target_ids", kotlinx.serialization.json.JsonArray(ids.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }).decodeList<PostPhoto>().groupBy { it.postId }.mapValues { (_, rows) -> rows.sortedBy { it.position }.map { it.key } }
    }

    fun loadMore() {
        val current = mutableState.value
        val last = current.posts.lastOrNull() ?: return
        if (current.loading || current.loadingMore || !current.hasMore) return
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loadingMore = true, error = null)
            try {
                val next = supabase.postgrest.rpc(
                    "get_social_feed",
                    buildJsonObject { put("before_time", last.createdAt); put("before_id", last.id); put("page_size", 25) },
                ).decodeList<FeedPost>()
                val existing = mutableState.value.posts.mapTo(HashSet(), FeedPost::id)
                val links = images.links("post", next.map { it.id })
                val photos = runCatching { loadPhotos(next.map { it.id }) }.getOrDefault(emptyMap())
                mutableState.value = mutableState.value.copy(
                    loadingMore = false,
                    hasMore = next.size == 25,
                    posts = mutableState.value.posts + next.filterNot { it.id in existing },
                    imageLinks = mutableState.value.imageLinks + links,
                    photos = mutableState.value.photos + photos,
                )
                val snapshot = mutableState.value
                val saved = snapshot.posts.filter { it.moderationState == "visible" }.take(100)
                val ids = saved.mapTo(HashSet(), FeedPost::id)
                withContext(Dispatchers.IO) { cache.write(userId, "feed", saved) }
                withContext(Dispatchers.IO) { cache.write(userId, "feed_images", snapshot.imageLinks.filterKeys { it in ids }) }
                withContext(Dispatchers.IO) { cache.write(userId, "feed_photos", snapshot.photos.filterKeys { it in ids }) }
                viewModelScope.launch { images.prefetch(links.values + photos.values.flatten()) }
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loadingMore = false, error = error.userMessage("Could not load more posts."))
            }
        }
    }

    fun clearFeedback() { mutableState.value = mutableState.value.copy(info = null, error = null) }

    fun loadComposerProfile() = viewModelScope.launch {
        val id = supabase.auth.currentSessionOrNull()?.user?.id ?: return@launch
        if (mutableState.value.composerProfile?.id == id) return@launch
        runCatching {
            supabase.from("profiles").select { filter { eq("id", id) } }.decodeSingle<MemberProfile>()
        }.getOrNull()?.let { mutableState.value = mutableState.value.copy(composerProfile = it) }
    }

    fun createPost(body: String, visibility: String, commentPolicy: String, photo: Uri? = null, photos: List<Uri> = emptyList()) {
        val author = userId ?: supabase.auth.currentSessionOrNull()?.user?.id
        val cleanBody = body.trim().ifEmpty { if (photo != null || photos.isNotEmpty()) "Photo" else "" }
        if (author == null || cleanBody.isEmpty() || cleanBody.length > 2200) {
            mutableState.value = mutableState.value.copy(error = "Post text must be between 1 and 2,200 characters.")
            return
        }
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                val selected = (if (photos.isNotEmpty()) photos else listOfNotNull(photo)).take(10)
                if (selected.isNotEmpty()) {
                    val keys = selected.map { images.upload(it) }
                    supabase.postgrest.rpc("create_photo_post", buildJsonObject {
                        put("post_body", cleanBody); put("post_visibility", visibility); put("comments_policy", commentPolicy)
                        put("image_keys", kotlinx.serialization.json.JsonArray(keys.map { kotlinx.serialization.json.JsonPrimitive(it) }))
                    })
                } else supabase.from("posts").insert(buildJsonObject {
                    put("author_id", author); put("body", cleanBody); put("visibility", visibility); put("comment_policy", commentPolicy)
                })
                mutableState.value = mutableState.value.copy(saving = false, info = "Post shared.")
                refresh("Post shared.")
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not share this post."))
            }
        }
    }

    fun toggleLike(post: FeedPost) = runAction(post.id) {
        val member = userId ?: return@runAction
        if (post.viewerLiked) {
            supabase.from("post_likes").delete { filter { eq("post_id", post.id); eq("member_id", member) } }
        } else {
            supabase.from("post_likes").insert(LikeRow(post.id, member))
        }
        updatePost(post.id) { it.copy(viewerLiked = !post.viewerLiked, likeCount = (it.likeCount + if (post.viewerLiked) -1 else 1).coerceAtLeast(0)) }
    }

    fun toggleBookmark(post: FeedPost) = runAction(post.id) {
        val member = userId ?: return@runAction
        if (post.viewerBookmarked) {
            supabase.from("post_bookmarks").delete { filter { eq("post_id", post.id); eq("member_id", member) } }
        } else {
            supabase.from("post_bookmarks").insert(BookmarkRow(post.id, member))
        }
        updatePost(post.id) { it.copy(viewerBookmarked = !post.viewerBookmarked) }
    }

    fun repost(post: FeedPost) = runAction(post.id) {
        val member = userId ?: return@runAction
        supabase.from("post_reposts").insert(RepostRow(post.id, member))
        mutableState.value = mutableState.value.copy(info = "Repost shared with original author attribution.")
    }

    fun comment(post: FeedPost, body: String, parentId: String? = null) = runAction(post.id) {
        val member = userId ?: return@runAction
        val clean = body.trim()
        require(clean.isNotEmpty() && clean.length <= 1000) { "Comment must be between 1 and 1,000 characters." }
        supabase.from("post_comments").insert(buildJsonObject {
            put("post_id", post.id); put("author_id", member); put("body", clean)
            if (parentId != null) put("parent_id", parentId)
        })
        updatePost(post.id) { it.copy(commentCount = it.commentCount + 1) }
        loadComments(post)
    }

    fun loadComments(post: FeedPost) {
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loadingComments = true, comments = emptyList())
            try {
                val comments = supabase.postgrest.rpc(
                    "get_threaded_comments",
                    buildJsonObject { put("target_post", post.id) },
                ).decodeList<PostComment>()
                mutableState.value = mutableState.value.copy(loadingComments = false, comments = comments)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loadingComments = false, error = error.userMessage("Could not load comments."))
            }
        }
    }

    fun toggleCommentLike(post: FeedPost, comment: PostComment) = runAction(post.id) {
        val me = userId ?: return@runAction
        if (comment.viewerLiked) supabase.from("comment_likes").delete { filter { eq("comment_id", comment.id); eq("member_id", me) } }
        else supabase.from("comment_likes").insert(buildJsonObject { put("comment_id", comment.id); put("member_id", me) })
        loadComments(post)
    }

    fun saveToCollection(post: FeedPost, name: String) = runAction(post.id) {
        val me = userId ?: return@runAction
        val clean = name.trim()
        require(clean.length in 1..60)
        val existing = supabase.from("saved_collections").select { filter { eq("owner_id", me); eq("name", clean) } }.decodeList<SavedCollection>().firstOrNull()
        val collection = existing ?: supabase.from("saved_collections").insert(buildJsonObject {
            put("owner_id", me); put("name", clean)
        }) { select() }.decodeSingle<SavedCollection>()
        supabase.from("saved_collection_posts").upsert(buildJsonObject {
            put("collection_id", collection.id); put("post_id", post.id)
        })
        mutableState.value = mutableState.value.copy(info = "Saved to $clean.")
    }

    fun isOwnPost(post: FeedPost): Boolean = post.authorId == (userId ?: supabase.auth.currentSessionOrNull()?.user?.id)

    fun reportPost(post: FeedPost, reasonCode: String, explanation: String) {
        val cleanExplanation = explanation.trim()
        if (cleanExplanation.length > 1000) {
            mutableState.value = mutableState.value.copy(error = "Report details must be at most 1,000 characters.")
            return
        }
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                val result = supabase.postgrest.rpc("submit_post_report", buildJsonObject {
                    put("target_post", post.id)
                    put("reason_code", reasonCode)
                    put("explanation_text", cleanExplanation)
                }).decodeSingle<ReportResult>()
                mutableState.value = mutableState.value.copy(saving = false)
                refresh(if (result.postWasHidden) "Report received. The post was hidden for moderator review." else "Report received for moderator review.")
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not submit report."))
            }
        }
    }

    fun appealPost(post: FeedPost, reason: String) {
        val cleanReason = reason.trim()
        if (cleanReason.length !in 10..1000) {
            mutableState.value = mutableState.value.copy(error = "Appeal reason must be 10–1,000 characters.")
            return
        }
        runModerationAction("Appeal submitted for review.") {
            supabase.postgrest.rpc("submit_post_appeal", buildJsonObject {
                put("target_post", post.id)
                put("reason_text", cleanReason)
            })
        }
    }

    fun appealSuspension(suspensionId: String, reason: String) {
        val cleanReason = reason.trim()
        if (cleanReason.length !in 10..1000) {
            mutableState.value = mutableState.value.copy(error = "Appeal reason must be 10–1,000 characters.")
            return
        }
        runModerationAction("Suspension appeal submitted for review.") {
            supabase.postgrest.rpc("submit_suspension_appeal", buildJsonObject {
                put("target_suspension", suspensionId)
                put("reason_text", cleanReason)
            })
        }
    }

    fun loadMyAppeals() {
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null)
            try {
                val appeals = supabase.postgrest.rpc("get_my_moderation_appeals").decodeList<MemberAppeal>()
                mutableState.value = mutableState.value.copy(saving = false, myAppeals = appeals)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not load appeals."))
            }
        }
    }

    private fun runModerationAction(successMessage: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                action()
                mutableState.value = mutableState.value.copy(saving = false)
                refresh(successMessage)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not complete the moderation action."))
            }
        }
    }

    private fun runAction(postId: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            try { action() }
            catch (error: Exception) { mutableState.value = mutableState.value.copy(error = error.userMessage("That action could not be completed.")) }
        }
    }

    private fun updatePost(postId: String, transform: (FeedPost) -> FeedPost) {
        mutableState.value = mutableState.value.copy(posts = mutableState.value.posts.map { if (it.id == postId) transform(it) else it })
    }
}

@Serializable
private data class ReportResult(
    @SerialName("report_id") val reportId: String,
    @SerialName("post_was_hidden") val postWasHidden: Boolean,
)
