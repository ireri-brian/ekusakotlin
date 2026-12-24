package org.ekusa.ekusapp.feature.membership

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.ekusa.ekusapp.core.media.MemberAvatar
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MemberDirectoryScreen(viewModel: MemberDirectoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Find your community", style = MaterialTheme.typography.headlineSmall)
        Text("Search EKUSA members by name, username, course, or year.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::search,
            label = { Text("Search members") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            state.loading -> CircularProgressIndicator(modifier = Modifier.padding(top = 24.dp))
            state.error != null -> Column(modifier = Modifier.padding(top = 16.dp)) {
                Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retry) { Text("Retry") }
            }
            state.query.length < 2 -> Text("Enter at least two characters to search.", modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium)
            state.members.isEmpty() -> Text("No members found.", modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium)
            else -> LazyColumn(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(state.members, key = MemberProfile::id) { member ->
                    MemberRow(
                        member,
                        blocked = member.id in state.blockedMemberIds,
                        onFollow = { viewModel.toggleFollow(member) },
                        onBlock = { viewModel.toggleBlock(member) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberRow(member: MemberProfile, blocked: Boolean, onFollow: () -> Unit, onBlock: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MemberAvatar(member.id, member.fullName)
            Text(member.fullName, fontWeight = FontWeight.SemiBold)
            if (member.isVerified) Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        Text("@${member.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text("${member.courseDepartment} · Year ${member.studyYear}", style = MaterialTheme.typography.bodySmall)
        if (!member.isSelf) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Button(onClick = onFollow) {
                    Text(when (member.followState) { "accepted" -> "Following"; "pending" -> "Requested"; else -> "Follow" })
                }
                TextButton(onClick = onBlock) { Text(if (blocked) "Unblock" else "Block") }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
    }
}
