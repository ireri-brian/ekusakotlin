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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun SocialFeedScreen(viewModel: SocialFeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var commentTarget by remember { mutableStateOf<FeedPost?>(null) }
    var commentText by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Connect", style = MaterialTheme.typography.headlineSmall)
                Text("Recent posts from your community", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = viewModel::refresh) { Text("Refresh") }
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
                        onLike = { viewModel.toggleLike(post) },
                        onBookmark = { viewModel.toggleBookmark(post) },
                        onRepost = { viewModel.repost(post) },
                        onComment = { commentTarget = post; commentText = ""; viewModel.loadComments(post) },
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
}

@Composable
private fun FeedPostCard(post: FeedPost, onLike: () -> Unit, onBookmark: () -> Unit, onRepost: () -> Unit, onComment: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(post.fullName, fontWeight = FontWeight.SemiBold)
                if (post.isVerified) Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text("@${post.username} · ${post.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall)
            Text(post.body, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(onClick = onLike) { Text("${if (post.viewerLiked) "Liked" else "Like"} · ${post.likeCount}") }
                TextButton(onClick = onComment) { Text("Comment · ${post.commentCount}") }
                TextButton(onClick = onRepost) { Text("Repost") }
                TextButton(onClick = onBookmark) { Text(if (post.viewerBookmarked) "Saved" else "Save") }
            }
        }
    }
}
