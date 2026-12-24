package org.ekusa.ekusapp.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.ekusa.ekusapp.core.data.InterestPreferences

@Composable
fun CommunityOnboarding(initial: Set<String>, onDone: (Set<String>) -> Unit) {
    var interests by remember { mutableStateOf(initial) }
    val pager = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = { onDone(interests) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Welcome to EKUSA", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
                    Box(Modifier.fillMaxWidth().height(180.dp).background(Brush.linearGradient(EkusBrandColors.loginGradient),
                        androidx.compose.foundation.shape.RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
                        Text(listOf("EKUSA", "Connect", "Your campus")[page], color = Color.White,
                            style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(listOf("Your campus community", "Find your people", "Personalize your feed")[page],
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(listOf("Discover official updates and campus events.", "Share stories and connect with registered members.",
                        "Choose topics you want to see on your dashboard. You can change them in Settings.")[page])
                    if (page == 2) InterestPreferences.choices.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { interest ->
                                FilterChip(selected = interest in interests, onClick = {
                                    interests = if (interest in interests) interests - interest else interests + interest
                                }, label = { Text(interest) })
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { index -> Box(Modifier.size(9.dp).background(
                    if (pager.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onDone(interests) }) { Text("Skip") }
                Button(onClick = {
                    if (pager.currentPage == 2) onDone(interests)
                    else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }) { Text(if (pager.currentPage == 2) "Finish" else "Next") }
            }
        }
    }
}
