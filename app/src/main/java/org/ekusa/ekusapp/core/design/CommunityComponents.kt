package org.ekusa.ekusapp.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset

@Composable
fun CommunityHero(onConnect: () -> Unit, onEvents: () -> Unit, updates: List<String> = emptyList(), interests: Set<String> = emptySet()) {
    val pager = rememberPagerState(pageCount = { 3 })
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(EkusBrandColors.loginGradient)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        HorizontalPager(state = pager) { page ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(listOf("EKUSA COMMUNITY", "CAMPUS UPDATES", "YOUR INTERESTS")[page],
                        color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelSmall)
                    Text(listOf("Welcome to your campus", updates.firstOrNull() ?: "Campus news",
                        interests.firstOrNull() ?: "Explore your community")[page],
                        color = Color.White, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, maxLines = 1)
                }
                TextButton(onClick = if (page == 1) onEvents else onConnect,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
                    Text(if (page == 1) "Events" else "Explore")
                }
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { index -> Box(Modifier.size(5.dp).background(
                Color.White.copy(alpha = if (index == pager.currentPage) 1f else .45f),
                androidx.compose.foundation.shape.CircleShape)) }
        }
    }
}

fun Modifier.communityWallpaper(): Modifier = when (ThemePreference.wallpaper) {
    "Glow" -> background(Brush.verticalGradient(listOf(Color(0x337755DD), Color.Transparent)))
    "Dew" -> drawBehind {
        val tint = Color(0x224A82DB)
        val step = 28.dp.toPx()
        var y = 0f
        while (y < size.height) {
            var x = 0f
            while (x < size.width) { drawCircle(tint, 1.5.dp.toPx(), Offset(x, y)); x += step }
            y += step
        }
    }
    else -> this
}

@Composable
fun CommunitySectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ActivityBadge(label: String) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center) {
        Text(label.take(1).uppercase(), color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CommunitySkeleton() {
    val transition = rememberInfiniteTransition(label = "Loading")
    val alpha by transition.animateFloat(.35f, .85f,
        infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "Pulse")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
        Box(Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
    }
}

@Composable
fun StorySkeleton() {
    val transition = rememberInfiniteTransition(label = "Story loading")
    val alpha by transition.animateFloat(.35f, .85f,
        infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "Story pulse")
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(4) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(68.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
                    androidx.compose.foundation.shape.CircleShape))
                Box(Modifier.size(width = 48.dp, height = 10.dp).background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha), RoundedCornerShape(6.dp)))
            }
        }
    }
}

@Composable
fun ChatSkeleton() {
    val transition = rememberInfiniteTransition(label = "Chat loading")
    val alpha by transition.animateFloat(.35f, .85f,
        infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "Chat pulse")
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(5) { index ->
            Box(Modifier.align(if (index % 2 == 0) Alignment.Start else Alignment.End)
                .fillMaxWidth(if (index % 2 == 0) .65f else .48f).height(if (index == 2) 72.dp else 42.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha), RoundedCornerShape(18.dp)))
        }
    }
}


@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)) {
    val transition = rememberInfiniteTransition(label = "Skeleton")
    val alpha by transition.animateFloat(.35f, .8f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "Pulse")
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha), shape))
}

@Composable
fun FeedSkeleton() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBlock(Modifier.size(42.dp), androidx.compose.foundation.shape.CircleShape)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SkeletonBlock(Modifier.size(110.dp, 14.dp))
                    SkeletonBlock(Modifier.size(72.dp, 10.dp))
                }
            }
            SkeletonBlock(Modifier.fillMaxWidth().height(180.dp))
            SkeletonBlock(Modifier.fillMaxWidth(.8f).height(14.dp))
        }
    }
}
