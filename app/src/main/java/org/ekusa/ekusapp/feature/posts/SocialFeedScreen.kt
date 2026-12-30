package org.ekusa.ekusapp.feature.posts

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import org.ekusa.ekusapp.core.design.EkusDesign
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SocialFeedScreen(viewModel: SocialFeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    org.ekusa.ekusapp.core.network.RefreshOnReconnect { viewModel.refresh() }
    var commentTarget by remember { mutableStateOf<FeedPost?>(null) }
    var commentText by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<FeedPost?>(null) }
    var appealTarget by remember { mutableStateOf<FeedPost?>(null) }
    var showAppeals by remember { mutableStateOf(false) }
    var collectionTarget by remember { mutableStateOf<FeedPost?>(null) }
    var deleteTarget by remember { mutableStateOf<FeedPost?>(null) }
    PullToRefreshBox(isRefreshing = state.loading && state.posts.isNotEmpty(), onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize()) {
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
                org.ekusa.ekusapp.core.design.CommunityEmptyState("Your feed starts here", "Follow members or share a post to get started.")
            }
        } else {
            items(state.posts, key = FeedPost::id) { post ->
                FeedPostCard(
                    post,
                    imageKeys = state.photos[post.id] ?: listOfNotNull(state.imageLinks[post.id]),
                    onLike = { viewModel.toggleLike(post) },
                    onBookmark = { viewModel.toggleBookmark(post) },
                    onRepost = { viewModel.repost(post) },
                    onComment = { commentTarget = post; commentText = ""; viewModel.loadComments(post) },
                    ownPost = viewModel.isOwnPost(post),
                    onReport = { reportTarget = post },
                    onAppeal = { appealTarget = post },
                    onDelete = { deleteTarget = post },
                    onCollection = { collectionTarget = post },
                )
            }
            if (state.hasMore) item {
                TextButton(onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) {
                    if (state.loadingMore) CircularProgressIndicator() else Text("Load more")
                }
            }
        }
      }
    }
    deleteTarget?.let { post ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete your post?") },
            confirmButton = { TextButton(onClick = { viewModel.deleteOwnPost(post); deleteTarget = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }

    collectionTarget?.let { post ->
        var name by remember(post.id) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { collectionTarget = null }, title = { Text("Save to collection") },
            text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Collection name") }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                viewModel.saveToCollection(post, name); collectionTarget = null
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { collectionTarget = null }) { Text("Cancel") } })
    }
    commentTarget?.let { post ->
        var replyTo by remember(post.id) { mutableStateOf<PostComment?>(null) }
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { commentTarget = null }) {
            Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MemberAvatar(post.authorId, post.fullName)
                    Column(Modifier.weight(1f)) {
                        Text(post.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("@${post.username}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Comments", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                val commentPostImages = state.photos[post.id] ?: listOfNotNull(state.imageLinks[post.id])
                if (commentPostImages.isNotEmpty()) {
                    RemoteImage(commentPostImages.first(), Modifier.fillMaxWidth().heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(18.dp)), "Post you are commenting on", ContentScale.Fit, showStatus = true)
                }
                if (post.body.isNotBlank()) Card(shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(post.body, Modifier.fillMaxWidth().padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                }
                if (state.loadingComments) CircularProgressIndicator()
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false)) {
                    val roots = state.comments.filter { it.parentId == null }
                    roots.forEach { root ->
                        val thread = listOf(root) + state.comments.filter { it.parentId == root.id }
                        items(thread, key = { it.id }) { comment ->
                            Column(Modifier.padding(start = if (comment.parentId == null) 0.dp else 24.dp, bottom = 8.dp)) {
                                Text(comment.authorName, fontWeight = FontWeight.SemiBold)
                                Text(comment.body)
                                Row {
                                    TextButton(onClick = { viewModel.toggleCommentLike(post, comment) }) {
                                        Text((if (comment.viewerLiked) "♥ " else "♡ ") + comment.likeCount)
                                    }
                                    if (comment.parentId == null) TextButton(onClick = { replyTo = comment }) { Text("Reply") }
                                }
                            }
                        }
                    }
                }
                replyTo?.let { TextButton(onClick = { replyTo = null }) { Text("Replying to ${it.authorUsername} · Cancel") } }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(commentText, { commentText = it.take(1000) }, label = { Text("Write a comment") },
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp), maxLines = 3)
                    IconButton(enabled = commentText.isNotBlank(), onClick = {
                        viewModel.comment(post, commentText, replyTo?.id); commentText = ""; replyTo = null
                    }) {
                        Icon(Icons.Outlined.Send, contentDescription = "Send comment",
                            tint = if (commentText.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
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
    imageKeys: List<String>,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onRepost: () -> Unit,
    onComment: () -> Unit,
    ownPost: Boolean,
    onReport: () -> Unit,
    onAppeal: () -> Unit,
    onDelete: () -> Unit,
    onCollection: () -> Unit,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val likeWithFeedback = {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onLike()
    }
    val photoTint = org.ekusa.ekusapp.core.design.PhotoTint(imageKeys.firstOrNull(), MaterialTheme.colorScheme.surfaceVariant)
    var galleryOpen by remember { mutableStateOf(false) }
    val compact = org.ekusa.ekusapp.core.design.ThemePreference.compactFeed
    var menuOpen by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp), shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
      Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MemberAvatar(post.authorId, post.fullName)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(post.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (post.isVerified) Icon(
                        Icons.Filled.Verified,
                        contentDescription = "Verified",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    "@" + post.username + " · " + post.createdAt.take(10),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (post.moderationState == "visible") Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreHoriz, "Post options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Save to collection") }, onClick = { menuOpen = false; onCollection() })
                    DropdownMenuItem(text = { Text("Repost") }, onClick = { menuOpen = false; onRepost() })
                    if (!ownPost) DropdownMenuItem(text = { Text("Report") }, onClick = { menuOpen = false; onReport() })
                    if (ownPost) DropdownMenuItem(text = { Text("Delete post", color = MaterialTheme.colorScheme.error) }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
        if (post.moderationState != "visible") {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    if (post.moderationState == "hidden") "This post is hidden while moderators review it."
                    else "This post was removed by a moderator.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (ownPost) TextButton(onClick = onAppeal, modifier = Modifier.padding(horizontal = 12.dp)) { Text("Appeal this decision") }
        } else {
            if (imageKeys.isNotEmpty()) {
                val pager = rememberPagerState(pageCount = { imageKeys.size })
                if (galleryOpen) org.ekusa.ekusapp.core.design.ImmersiveGallery(imageKeys, pager.currentPage) { galleryOpen = false }
                val burst = remember { Animatable(0f) }
                var taps by remember { mutableIntStateOf(0) }
                val liked by rememberUpdatedState(post.viewerLiked)
                val like by rememberUpdatedState(likeWithFeedback)
                LaunchedEffect(taps) {
                    if (taps > 0 && !org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) {
                        burst.snapTo(0f)
                        burst.animateTo(1f, androidx.compose.animation.core.tween(180))
                        burst.animateTo(0f, androidx.compose.animation.core.tween(450))
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(photoTint.copy(alpha = 0.16f))
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { galleryOpen = true }, onDoubleTap = {
                                taps++
                                if (!liked) like()
                            })
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.fillMaxWidth().heightIn(min = if (compact) 120.dp else 180.dp, max = if (compact) 180.dp else 500.dp),
                    ) { page ->
                        RemoteImage(
                            imageKeys[page],
                            Modifier.fillMaxWidth().heightIn(min = if (compact) 120.dp else 180.dp, max = if (compact) 180.dp else 500.dp),
                            contentScale = ContentScale.Fit,
                            publicCache = post.visibility == "public",
                            showStatus = true,
                        )
                    }
                    if (imageKeys.size > 1) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                "${pager.currentPage + 1}/${imageKeys.size}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    if (burst.value > 0f) Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(84.dp).graphicsLayer {
                            scaleX = 0.6f + burst.value * 0.8f
                            scaleY = scaleX
                            alpha = burst.value
                        },
                    )
                }
            } else if (post.body.isNotBlank()) {
                var textLiked by remember(post.id) { mutableIntStateOf(0) }
                val liked by rememberUpdatedState(post.viewerLiked)
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = .88f),
                        MaterialTheme.colorScheme.tertiary.copy(alpha = .8f),
                        MaterialTheme.colorScheme.secondary,
                    ))).pointerInput(Unit) { detectTapGestures(onDoubleTap = { textLiked++; if (!liked) likeWithFeedback() }) }
                    .padding(horizontal = 22.dp, vertical = 26.dp), contentAlignment = Alignment.CenterStart) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("A NOTE FROM ${post.fullName.uppercase()}", color = Color.White.copy(alpha = .8f),
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(post.body, color = Color.White, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold, lineHeight = MaterialTheme.typography.headlineSmall.lineHeight)
                        Text("DOUBLE TAP TO LIKE", color = Color.White.copy(alpha = .72f), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (imageKeys.isNotEmpty() && post.body.isNotBlank()) Text(
                post.body,
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val scale by animateFloatAsState(
                    if (post.viewerLiked && !org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) 1.15f else 1f,
                    label = "Like",
                )
                IconButton(onClick = { likeWithFeedback() }) {
                    Icon(
                        if (post.viewerLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        if (post.viewerLiked) "Unlike" else "Like",
                        tint = if (post.viewerLiked) Color(0xFFE63E73) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                    )
                }
                Text(
                    "${post.likeCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                IconButton(onClick = onComment) {
                    Icon(Icons.Outlined.ChatBubbleOutline, "Comments", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "${post.commentCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onBookmark) {
                    Icon(
                        if (post.viewerBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        if (post.viewerBookmarked) "Remove bookmark" else "Save post",
                        tint = if (post.viewerBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(min = 1.dp, max = 1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        )
    }
    }
}
