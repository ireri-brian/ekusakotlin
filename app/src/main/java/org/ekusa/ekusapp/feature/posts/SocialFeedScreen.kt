package org.ekusa.ekusapp.feature.posts

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.feature.status.PhotoStatusStrip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.media.MemberAvatar
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun SocialFeedScreen(viewModel: SocialFeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    org.ekusa.ekusapp.core.network.RefreshOnReconnect { viewModel.refresh() }
    var commentTarget by remember { mutableStateOf<FeedPost?>(null) }
    var commentText by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<FeedPost?>(null) }
    var appealTarget by remember { mutableStateOf<FeedPost?>(null) }
    var showAppeals by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<FeedPost?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 24.dp),
    ) {
        item { Box(Modifier.padding(horizontal = 16.dp)) { PhotoStatusStrip() } }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Community feed", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Updates from your community", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { showAppeals = true; viewModel.loadMyAppeals() }) { Text("Appeals") }
                IconButton(onClick = viewModel::refresh) { Icon(Icons.Outlined.Refresh, contentDescription = "Refresh feed") }
            }
        }
        state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        if (state.cached) item { Text("Showing saved posts", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        state.info?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.primary) } }
        if (state.loading && state.posts.isEmpty()) {
            item { Box(Modifier.padding(16.dp)) { org.ekusa.ekusapp.core.design.FeedSkeleton() } }
        } else if (state.posts.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Your feed starts here", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text("Follow members or share a post to bring the community into your feed.", color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        } else {
            items(state.posts, key = FeedPost::id) { post ->
                FeedPostCard(
                    post,
                    imageKey = state.imageLinks[post.id],
                    onLike = { viewModel.toggleLike(post) },
                    onBookmark = { viewModel.toggleBookmark(post) },
                    onRepost = { viewModel.repost(post) },
                    onComment = { commentTarget = post; commentText = ""; viewModel.loadComments(post) },
                    ownPost = viewModel.isOwnPost(post),
                    onReport = { reportTarget = post },
                    onAppeal = { appealTarget = post },
                    onDelete = { deleteTarget = post },
                )
            }
            if (state.hasMore) item {
                TextButton(onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) {
                    if (state.loadingMore) CircularProgressIndicator() else Text("Load more")
                }
            }
        }
    }
    deleteTarget?.let { post ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete your post?") },
            confirmButton = { TextButton(onClick = { viewModel.deleteOwnPost(post); deleteTarget = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }

    commentTarget?.let { post ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { commentTarget = null },
            title = { Text("Comment on ${post.username}'s post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${post.commentCount} comments", style = MaterialTheme.typography.bodySmall)
                    if (state.loadingComments) CircularProgressIndicator()
                    else state.comments.forEach { comment ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(comment.authorName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text(comment.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedTextField(commentText, { commentText = it }, label = { Text("Write a comment") }, minLines = 2, maxLines = 4)
                }
            },
            confirmButton = {
                Button(enabled = commentText.isNotBlank(), onClick = { viewModel.comment(post, commentText); commentTarget = null }) { Text("Post comment") }
            },
            dismissButton = { TextButton(onClick = { commentTarget = null }) { Text("Close") } },
        )
    }

    reportTarget?.let { post ->
        var reason by remember(post.id) { mutableStateOf("spam") }
        var explanation by remember(post.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text("Report post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose the closest reason. Reports are reviewed by EKUSA moderators.", style = MaterialTheme.typography.bodySmall)
                    listOf("spam", "harassment", "hate", "nudity", "violence", "misinformation", "other").chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { code -> FilterChip(selected = reason == code, onClick = { reason = code }, label = { Text(code.replaceFirstChar(Char::uppercase)) }) }
                        }
                    }
                    OutlinedTextField(explanation, { explanation = it.take(1000) }, label = { Text("Optional details") }, minLines = 2, maxLines = 4)
                }
            },
            confirmButton = { Button(enabled = !state.saving, onClick = { viewModel.reportPost(post, reason, explanation); reportTarget = null }) { Text("Submit report") } },
            dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("Cancel") } },
        )
    }

    appealTarget?.let { post ->
        var reason by remember(post.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { appealTarget = null },
            title = { Text("Appeal post decision") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Explain why this post should be restored. The reason must be 10â€“1,000 characters.")
                    OutlinedTextField(reason, { reason = it.take(1000) }, label = { Text("Appeal reason") }, minLines = 3, maxLines = 6)
                }
            },
            confirmButton = { Button(enabled = !state.saving && reason.trim().length in 10..1000, onClick = { viewModel.appealPost(post, reason); appealTarget = null }) { Text("Submit appeal") } },
            dismissButton = { TextButton(onClick = { appealTarget = null }) { Text("Cancel") } },
        )
    }

    if (showAppeals) {
        AlertDialog(
            onDismissRequest = { showAppeals = false },
            title = { Text("My appeals") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.saving && state.myAppeals.isEmpty()) CircularProgressIndicator()
                    else if (state.myAppeals.isEmpty()) Text("You have no appeals.")
                    else state.myAppeals.forEach { appeal ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (appeal.postId != null) "Post appeal Â· ${appeal.state}" else "Suspension appeal Â· ${appeal.state}", fontWeight = FontWeight.SemiBold)
                            Text(appeal.reason, style = MaterialTheme.typography.bodySmall)
                            appeal.resolutionNote?.takeIf(String::isNotBlank)?.let { Text("Moderator: $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppeals = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun FeedPostCard(
    post: FeedPost,
    imageKey: String?,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onRepost: () -> Unit,
    onComment: () -> Unit,
    ownPost: Boolean,
    onReport: () -> Unit,
    onAppeal: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val likeWithFeedback = {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onLike()
    }
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MemberAvatar(post.authorId, post.fullName)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(post.fullName, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (post.isVerified) Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Text("@"+post.username+" · "+post.createdAt.take(10), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (post.moderationState == "visible") Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreHoriz, "Post options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Repost") }, onClick = { menuOpen = false; onRepost() })
                    if (!ownPost) DropdownMenuItem(text = { Text("Report") }, onClick = { menuOpen = false; onReport() })
                    if (ownPost) DropdownMenuItem(text = { Text("Delete post") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
        if (post.moderationState != "visible") {
            Text(if (post.moderationState == "hidden") "This post is hidden while moderators review it."
                else "This post was removed by a moderator.", color = MaterialTheme.colorScheme.error)
            if (ownPost) TextButton(onClick = onAppeal) { Text("Appeal this decision") }
        } else {
            imageKey?.let {
                val burst = remember { Animatable(0f) }
                var taps by remember { mutableIntStateOf(0) }
                val liked by rememberUpdatedState(post.viewerLiked)
                val like by rememberUpdatedState(likeWithFeedback)
                LaunchedEffect(taps) {
                    if (taps > 0) {
                        burst.snapTo(0f)
                        burst.animateTo(1f, androidx.compose.animation.core.tween(180))
                        burst.animateTo(0f, androidx.compose.animation.core.tween(450))
                    }
                }
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            taps++
                            if (!liked) like()
                        })
                    }, contentAlignment = Alignment.Center) {
                    RemoteImage(it, Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 500.dp),
                        contentScale = ContentScale.Fit, publicCache = post.visibility == "public", showStatus = true)
                    if (burst.value > 0f) Icon(Icons.Filled.Favorite, contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(80.dp).graphicsLayer {
                            scaleX = .6f + burst.value * .8f
                            scaleY = scaleX
                            alpha = burst.value
                        }.then(Modifier))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val scale by animateFloatAsState(if (post.viewerLiked) 1.15f else 1f, label = "Like")
                IconButton(onClick = { likeWithFeedback() }) {
                    Icon(if (post.viewerLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        if (post.viewerLiked) "Unlike" else "Like",
                        tint = if (post.viewerLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                }
                Text("${post.likeCount}", style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = onComment) { Icon(Icons.Outlined.ChatBubbleOutline, "Comments") }
                Text("${post.commentCount}", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onBookmark) {
                    Icon(if (post.viewerBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        if (post.viewerBookmarked) "Remove bookmark" else "Save post",
                        tint = if (post.viewerBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
            if (post.body.isNotBlank()) Text(post.body, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 1.dp, max = 1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }
}
