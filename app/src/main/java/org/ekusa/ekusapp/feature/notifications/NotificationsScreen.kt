package org.ekusa.ekusapp.feature.notifications

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import org.ekusa.ekusapp.core.design.ActivityBadge
import org.ekusa.ekusapp.core.design.EkusDesign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun NotificationsScreen(onBack: () -> Unit, viewModel: NotificationViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    org.ekusa.ekusapp.core.network.RefreshOnReconnect { viewModel.refresh() }
    val context = LocalContext.current
    val hasNotificationPermission = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.registerPushInstallation()
    }
    var preferences by remember(state.preferences) { mutableStateOf(state.preferences) }
    var quietStart by remember(state.preferences) { mutableStateOf(state.preferences.quietStart.take(5)) }
    var quietEnd by remember(state.preferences) { mutableStateOf(state.preferences.quietEnd.take(5)) }
    var showPreferences by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text("Notifications", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = viewModel::refresh) { Text("Refresh") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (!hasNotificationPermission && Build.VERSION.SDK_INT >= 33) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Allow push notifications", style = MaterialTheme.typography.titleMedium)
                    Text("EKUSA alerts will still appear in this inbox until you allow system notifications.")
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
                }
            }
        }

        TextButton(onClick = { showPreferences = !showPreferences }) {
            Text(if (showPreferences) "Hide notification settings" else "Notification settings")
        }
        if (showPreferences) Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Push preferences", style = MaterialTheme.typography.titleMedium)
                PreferenceSwitch("Push notifications", preferences.pushEnabled) { preferences = preferences.copy(pushEnabled = it) }
                PreferenceSwitch("Official announcements", preferences.announcementsEnabled) { preferences = preferences.copy(announcementsEnabled = it) }
                PreferenceSwitch("Social and follow activity", preferences.socialEnabled) { preferences = preferences.copy(socialEnabled = it) }
                PreferenceSwitch("Messages", preferences.messagesEnabled) { preferences = preferences.copy(messagesEnabled = it) }
                PreferenceSwitch("System updates", preferences.systemEnabled) { preferences = preferences.copy(systemEnabled = it) }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                PreferenceSwitch("Quiet hours", preferences.quietHoursEnabled) { preferences = preferences.copy(quietHoursEnabled = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(quietStart, { quietStart = it.filter { character -> character.isDigitOrColon() }.take(5) }, label = { Text("From (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(quietEnd, { quietEnd = it.filter { character -> character.isDigitOrColon() }.take(5) }, label = { Text("Until (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Time zone: ${preferences.timezoneName}", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !state.saving, onClick = {
                    viewModel.savePreferences(preferences.copy(quietStart = quietStart, quietEnd = quietEnd))
                }) {
                    if (state.saving) CircularProgressIndicator() else Text("Save preferences")
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Recent activity", style = MaterialTheme.typography.titleLarge)
            if (state.notifications.any { it.readAt == null }) TextButton(onClick = viewModel::markAllRead) { Text("Mark all read") }
        }
        if (state.cached) Text("Showing saved notifications", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.loading && state.notifications.isEmpty()) org.ekusa.ekusapp.core.design.CommunitySkeleton()
        else if (state.notifications.isEmpty()) org.ekusa.ekusapp.core.design.CommunityEmptyState("You’re all caught up", "New activity will appear here.")
        state.notifications.groupBy { it.createdAt.take(10) }.forEach { (date, entries) ->
          Text(date, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
          entries.groupBy { item -> if (item.resourceId != null) "${item.kind}:${item.resourceType}:${item.resourceId}" else item.id }
            .values.forEach { group ->
            var expanded by remember(group.first().id) { mutableStateOf(false) }
            if (group.size > 1) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${group.first().title} · ${group.size} updates", fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Show updates") }
                        if (expanded) group.forEach { entry ->
                            Text(entry.title, style = MaterialTheme.typography.titleSmall)
                            if (entry.body.isNotBlank()) Text(entry.body, style = MaterialTheme.typography.bodySmall)
                        }
                        if (group.any { it.readAt == null }) TextButton(onClick = {
                            group.filter { it.readAt == null }.forEach(viewModel::markRead)
                        }) { Text("Mark group read") }
                    }
                }
            } else group.forEach { item ->
            val unread = item.readAt == null
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = if (unread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                border = if (unread) EkusDesign.accentHairline(alpha = 0.28f) else EkusDesign.hairline(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                  ActivityBadge(item.kind)
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (unread) Box(
                            Modifier
                                .padding(start = 8.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    if (item.body.isNotBlank()) Text(
                        item.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            item.createdAt.take(16).replace('T', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (unread) TextButton(onClick = { viewModel.markRead(item) }) { Text("Mark as read") }
                    }
                  }
                }
            }
          }
        }
    }
}
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun Char.isDigitOrColon(): Boolean = isDigit() || this == ':'
