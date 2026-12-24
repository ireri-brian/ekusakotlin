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
fun HomeCommunityPreview(onConnect: () -> Unit, interests: Set<String> = emptySet(), stories: PhotoStatusViewModel = hiltViewModel(), feed: SocialFeedViewModel = hiltViewModel()) {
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
        val recommendations = feedState.posts.filter { it.moderationState == "visible" }
            .sortedByDescending { post -> interests.count { interest -> post.body.contains(interest, ignoreCase = true) } }
        if (recommendations.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("For you", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onConnect) { Text("View feed") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(recommendations.take(8), key = { it.id }) { post ->
                    Surface(Modifier.width(180.dp).clickable(onClick = onConnect), shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column {
                            val image = feedState.imageLinks[post.id]
                            if (image != null) RemoteImage(image, Modifier.fillMaxWidth().height(100.dp),
                                "Photo by ${post.fullName}", ContentScale.Crop, showStatus = true)
                            Column(Modifier.padding(10.dp)) {
                                Text(post.fullName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(post.body, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
