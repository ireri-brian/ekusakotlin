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
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(EkusBrandColors.loginGradient)).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalPager(state = pager) { page ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOf("EKUSA COMMUNITY", "CAMPUS UPDATES", "YOUR INTERESTS")[page], color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelMedium)
                Text(listOf("Welcome to your campus", updates.firstOrNull() ?: "Campus news", interests.firstOrNull() ?: "Explore your community")[page],
                    color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(listOf("News, people and events from your association.", updates.getOrNull(1) ?: "See the latest announcements.",
                    interests.joinToString().ifBlank { "Choose interests in Settings." })[page], color = Color.White, maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index -> Box(Modifier.size(7.dp).background(Color.White.copy(alpha = if (index == pager.currentPage) 1f else .45f),
                androidx.compose.foundation.shape.CircleShape)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onConnect, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Explore feed") }
            TextButton(onClick = onEvents, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Campus events") }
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
