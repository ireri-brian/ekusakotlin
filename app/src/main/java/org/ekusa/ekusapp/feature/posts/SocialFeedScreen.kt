package org.ekusa.ekusapp.feature.posts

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
    var commentTarget by remember { mutableStateOf<FeedPost?>(null) }
    var commentText by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<FeedPost?>(null) }
    var appealTarget by remember { mutableStateOf<FeedPost?>(null) }
    var showAppeals by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Connect", style = MaterialTheme.typography.headlineSmall)
                Text("Recent posts from your community", style = MaterialTheme.typography.bodyMedium)
            }
            Row {
                TextButton(onClick = { showAppeals = true; viewModel.loadMyAppeals() }) { Text("My appeals") }
                TextButton(onClick = viewModel::refresh) { Text("Refresh") }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp)) }
        if (state.loading && state.posts.isEmpty()) {
            CircularProgressIndicator(modifier = Modifier.padding(24.dp))
        } else if (state.posts.isEmpty()) {
            Text("Follow members to see their posts here. Your own posts will appear too.", modifier = Modifier.padding(top = 24.dp))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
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
                    )
                }
            item {
                if (state.hasMore) {
                    TextButton(onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) {
                        if (state.loadingMore) CircularProgressIndicator() else Text("Load more")
                    }
                }
            }
            }
        }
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
                    Text("Explain why this post should be restored. The reason must be 10–1,000 characters.")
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
                            Text(if (appeal.postId != null) "Post appeal · ${appeal.state}" else "Suspension appeal · ${appeal.state}", fontWeight = FontWeight.SemiBold)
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
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MemberAvatar(post.authorId, post.fullName)
                Text(post.fullName, fontWeight = FontWeight.SemiBold)
                if (post.isVerified) Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text("@${post.username} · ${post.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall)
            Text(post.body, style = MaterialTheme.typography.bodyLarge)
            imageKey?.let { RemoteImage(it, Modifier.fillMaxWidth().heightIn(max = 360.dp)) }
            if (post.moderationState != "visible") {
                Text(
                    if (post.moderationState == "hidden") "This post is hidden while moderators review it." else "This post was removed by a moderator.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (ownPost) TextButton(onClick = onAppeal) { Text("Appeal this decision") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = onLike) { Text("${if (post.viewerLiked) "Liked" else "Like"} · ${post.likeCount}") }
                    TextButton(onClick = onComment) { Text("Comment · ${post.commentCount}") }
                    TextButton(onClick = onRepost) { Text("Repost") }
                    TextButton(onClick = onBookmark) { Text(if (post.viewerBookmarked) "Saved" else "Save") }
                    if (!ownPost) TextButton(onClick = onReport) { Text("Report") }
                }
            }
        }
    }
}
