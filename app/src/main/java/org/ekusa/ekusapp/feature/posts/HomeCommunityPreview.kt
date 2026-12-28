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
import org.ekusa.ekusapp.core.design.EkusDesign
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.feature.status.PhotoStatusViewModel

@Composable
fun HomeCommunityPreview(
    onConnect: () -> Unit,
    interests: Set<String> = emptySet(),
    stories: PhotoStatusViewModel = hiltViewModel(),
    feed: SocialFeedViewModel = hiltViewModel(),
) {
    val storyState by stories.state.collectAsStateWithLifecycle()
    val feedState by feed.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { stories.refresh(); feed.refresh() }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (storyState.items.isNotEmpty()) {
            Text(
                "Stories",
                modifier = Modifier.padding(horizontal = 18.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(storyState.items.distinctBy { it.authorId }, key = { it.authorId }) { story ->
                    Column(
                        Modifier.width(68.dp).clickable(onClick = onConnect),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Brush.sweepGradient(EkusBrandColors.loginGradient))
                                .padding(2.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .padding(2.dp),
                        ) {
                            RemoteImage(
                                story.imageKey,
                                Modifier.fillMaxSize().clip(CircleShape),
                                "Story by ${story.fullName}",
                                ContentScale.Crop,
                                showStatus = true,
                            )
                        }
                        Text(
                            story.fullName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        val recommendations = feedState.posts.filter { it.moderationState == "visible" }
            .sortedByDescending { post -> interests.count { interest -> post.body.contains(interest, ignoreCase = true) } }
        if (recommendations.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("For you", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onConnect) { Text("View feed") }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(recommendations.take(8), key = { it.id }) { post ->
                    Surface(
                        onClick = onConnect,
                        modifier = Modifier.width(196.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = EkusDesign.hairline(alpha = 0.65f),
                        shadowElevation = 2.dp,
                    ) {
                        Column {
                            val image = feedState.imageLinks[post.id]
                            if (image != null) RemoteImage(
                                image,
                                Modifier.fillMaxWidth().height(108.dp),
                                "Photo by ${post.fullName}",
                                ContentScale.Crop,
                                showStatus = true,
                            )
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    post.fullName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    post.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
