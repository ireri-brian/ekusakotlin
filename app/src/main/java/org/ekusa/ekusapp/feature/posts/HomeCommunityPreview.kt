package org.ekusa.ekusapp.feature.posts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.feature.status.PhotoStatusViewModel

@Composable
fun HomeCommunityPreview(onConnect: () -> Unit, stories: PhotoStatusViewModel = hiltViewModel(), feed: SocialFeedViewModel = hiltViewModel()) {
    val storyState by stories.state.collectAsStateWithLifecycle()
    val feedState by feed.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { stories.refresh(); feed.refresh() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (storyState.items.isNotEmpty()) {
            Text("Stories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(storyState.items.distinctBy { it.authorId }, key = { it.authorId }) { story ->
                    Column(Modifier.width(64.dp).clickable(onClick = onConnect), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(58.dp).clip(CircleShape).background(Brush.sweepGradient(EkusBrandColors.loginGradient)).padding(3.dp)) {
                            RemoteImage(story.imageKey, Modifier.fillMaxSize().clip(CircleShape), "Story by ${story.fullName}", ContentScale.Crop, showStatus = true)
                        }
                        Text(story.fullName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        val photos = feedState.posts.filter { feedState.imageLinks[it.id] != null && it.moderationState == "visible" }
        if (photos.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Community photos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onConnect) { Text("View feed") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(photos.take(8), key = { it.id }) { post ->
                    Box(Modifier.size(112.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onConnect)) {
                        feedState.imageLinks[post.id]?.let {
                            RemoteImage(it, Modifier.fillMaxSize(), "Photo by ${post.fullName}", ContentScale.Crop,
                                publicCache = post.visibility == "public", showStatus = true)
                        }
                    }
                }
            }
        }
    }
}
