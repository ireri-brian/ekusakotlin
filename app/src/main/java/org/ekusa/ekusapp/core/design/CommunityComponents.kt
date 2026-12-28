package org.ekusa.ekusapp.core.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun CommunityHero(onConnect: () -> Unit, onEvents: () -> Unit, updates: List<String> = emptyList(), interests: Set<String> = emptySet()) {
    val pager = rememberPagerState(pageCount = { 3 })
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .shadow(elevation = 8.dp, shape = shape, ambientColor = EkusBrandColors.Blue.copy(alpha = 0.25f), spotColor = EkusBrandColors.Violet.copy(alpha = 0.28f))
            .clip(shape)
            .background(Brush.linearGradient(EkusBrandColors.loginGradient))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizontalPager(state = pager) { page ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.18f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                listOf("EKUSA COMMUNITY", "CAMPUS UPDATES", "YOUR INTERESTS")[page],
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Text(
                            listOf(
                                "Welcome to your campus",
                                updates.firstOrNull() ?: "Latest campus news",
                                interests.firstOrNull() ?: "Explore your community",
                            )[page],
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        onClick = if (page == 1) onEvents else onConnect,
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    ) {
                        Text(
                            if (page == 1) "Events" else "Explore",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { index ->
                    val selected = index == pager.currentPage
                    val width by animateDpAsState(
                        targetValue = if (selected) 20.dp else 6.dp,
                        animationSpec = tween(if (ThemePreference.reducedMotion) 0 else 220),
                        label = "Hero dot",
                    )
                    Box(
                        Modifier
                            .size(width = width, height = 5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (selected) 1f else 0.42f)),
                    )
                }
            }
        }
    }
}

fun Modifier.communityWallpaper(): Modifier = when (ThemePreference.wallpaper) {
    "Glow" -> background(
        Brush.verticalGradient(
            listOf(
                Color(0x286344D4),
                Color(0x0D1A64E8),
                Color.Transparent,
            )
        )
    )
    "Dew" -> drawBehind {
        val tint = Color(0x1C3B7CE0)
        val step = 28.dp.toPx()
        var y = step / 2f
        while (y < size.height) {
            var x = step / 2f
            while (x < size.width) {
                drawCircle(tint, 1.4.dp.toPx(), Offset(x, y))
                x += step
            }
            y += step
        }
    }
    else -> this
}

@Composable
fun CommunitySectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ActivityBadge(label: String) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .size(44.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer,
                    )
                )
            )
            .border(EkusDesign.accentHairline(alpha = 0.16f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun CommunitySkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBlock(Modifier.fillMaxWidth(0.62f).height(18.dp), RoundedCornerShape(8.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(92.dp), RoundedCornerShape(20.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(18.dp))
    }
}

@Composable
fun StorySkeleton() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(4) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBlock(Modifier.size(66.dp), CircleShape)
                SkeletonBlock(Modifier.size(width = 48.dp, height = 10.dp), RoundedCornerShape(6.dp))
            }
        }
    }
}

@Composable
fun ChatSkeleton() {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(5) { index ->
            SkeletonBlock(
                Modifier
                    .align(if (index % 2 == 0) Alignment.Start else Alignment.End)
                    .fillMaxWidth(if (index % 2 == 0) 0.65f else 0.48f)
                    .height(if (index == 2) 72.dp else 44.dp),
                RoundedCornerShape(18.dp),
            )
        }
    }
}

@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)) {
    if (ThemePreference.reducedMotion) {
        Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        return
    }
    val transition = rememberInfiniteTransition(label = "Skeleton shimmer")
    val phase by transition.animateFloat(-1f, 2f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "Shimmer")
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surface
    Box(
        modifier
            .clip(shape)
            .drawBehind {
                val x = size.width * phase
                drawRect(
                    Brush.linearGradient(
                        listOf(base, highlight, base),
                        start = Offset(x - size.width * 0.45f, 0f),
                        end = Offset(x + size.width * 0.45f, size.height),
                    )
                )
            }
    )
}

@Composable
fun FeedSkeleton() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBlock(Modifier.size(42.dp), CircleShape)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBlock(Modifier.size(120.dp, 13.dp), RoundedCornerShape(6.dp))
                    SkeletonBlock(Modifier.size(76.dp, 10.dp), RoundedCornerShape(6.dp))
                }
            }
            SkeletonBlock(Modifier.fillMaxWidth().height(190.dp), RoundedCornerShape(20.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.78f).height(13.dp), RoundedCornerShape(6.dp))
        }
    }
}
