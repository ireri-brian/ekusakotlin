package org.ekusa.ekusapp.feature.administration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AdministrationScreen(onBack: () -> Unit, viewModel: AdministrationViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var suspensionTarget by remember { mutableStateOf<AdminMember?>(null) }
    var permissionTarget by remember { mutableStateOf<AdminMember?>(null) }
    var editingPosition by remember { mutableStateOf<AdminPosition?>(null) }
    var positionName by remember { mutableStateOf("") }
    var positionDescription by remember { mutableStateOf("") }
    var suspensionAppealOpen by remember { mutableStateOf(false) }
    var thresholdText by remember(state.reportThreshold) { mutableStateOf(state.reportThreshold.toString()) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text("Administration", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = viewModel::refresh) { Text("Refresh") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (state.loading) CircularProgressIndicator()

        if (state.capabilities.isSuspended) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Account suspended", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Text(state.capabilities.suspensionReason.orEmpty())
                    Text("Access returns after ${state.capabilities.suspensionEndsAt.orEmpty().take(10)}.", style = MaterialTheme.typography.bodySmall)
                    if (state.activeSuspensionId != null) TextButton(onClick = { suspensionAppealOpen = true }) { Text("Appeal suspension") }
                }
            }
        }

        if (!state.capabilities.hasAdministrationAccess && !state.capabilities.isSuspended) {
            Text("You don’t have administration access.")
        }

        if (state.capabilities.canManageMembers || state.capabilities.canVerifyAccounts || state.capabilities.canSuspendMembers || state.capabilities.canManageRoles) {
            Text("Member operations", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = state.searchText,
                onValueChange = viewModel::searchMembers,
                label = { Text("Search name, username, or course") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.searchText.trim().length < 2) Text("Enter at least two characters to search.", style = MaterialTheme.typography.bodySmall)
            if (state.searching) CircularProgressIndicator()
            state.members.forEach { member ->
                AdminMemberCard(
                    member = member,
                    state = state,
                    onVerify = { viewModel.setVerified(member, !member.isVerified) },
                    onSuspend = { suspensionTarget = member },
                    onLiftSuspension = { viewModel.liftSuspension(member) },
                    onAdminRole = { viewModel.setAdminRole(member, it) },
                    onPosition = { position, assigned -> viewModel.setMemberPosition(member, position, assigned) },
                    onManagePermissions = { permissionTarget = member },
                )
            }
        }

        if (state.capabilities.canManageRoles && state.capabilities.isSuperAdmin) {
            Text("Official positions", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = positionName,
                onValueChange = { positionName = it.take(100) },
                label = { Text("Position name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = positionDescription,
                onValueChange = { positionDescription = it.take(500) },
                label = { Text("Description") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !state.saving && positionName.trim().length >= 3, onClick = {
                    viewModel.savePosition(editingPosition, positionName, positionDescription, editingPosition?.active ?: true)
                    editingPosition = null
                    positionName = ""
                    positionDescription = ""
                }) { Text(if (editingPosition == null) "Create position" else "Save position") }
                if (editingPosition != null) TextButton(onClick = {
                    editingPosition = null
                    positionName = ""
                    positionDescription = ""
                }) { Text("Cancel edit") }
            }
            state.positions.forEach { position ->
                AdminPositionCard(
                    position = position,
                    permissions = state.permissions,
                    saving = state.saving,
                    onEdit = {
                        editingPosition = position
                        positionName = position.name
                        positionDescription = position.description
                    },
                    onSetActive = { viewModel.savePosition(position, position.name, position.description, it) },
                    onPermission = { permission, granted -> viewModel.setPositionPermission(position, permission, granted) },
                )
            }
        }

        if (state.capabilities.canReadAudit) {
            Text("Administrative activity", style = MaterialTheme.typography.titleLarge)
            if (state.auditEntries.isEmpty()) Text("No administrative actions recorded yet.")
            state.auditEntries.forEach { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(entry.action.replace('.', ' '), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("${entry.actorName} · ${entry.resourceType}", style = MaterialTheme.typography.bodySmall)
                        Text(entry.createdAt.take(16).replace('T', ' '), style = MaterialTheme.typography.labelSmall)
                        if (entry.detailsText != "{}") Text(entry.detailsText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (state.capabilities.canReviewReports) {
            Text("Moderation", style = MaterialTheme.typography.titleLarge)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Automatic hiding", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Hide a post after this many distinct members report it. Moderators can restore or remove it after review.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = thresholdText,
                            onValueChange = { thresholdText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Report threshold (2–20)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(enabled = !state.saving, onClick = { viewModel.saveReportThreshold(thresholdText) }) { Text("Save") }
                    }
                }
            }
            Text("Open reports (${state.reportQueue.size})", style = MaterialTheme.typography.titleMedium)
            if (state.reportQueue.isEmpty()) Text("No open reports.", style = MaterialTheme.typography.bodySmall)
            state.reportQueue.forEach { report ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("${report.reasonCode.replaceFirstChar(Char::uppercase)} · ${report.openReportCount} open report(s)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("Reported by ${report.reporterName} (@${report.reporterUsername})", style = MaterialTheme.typography.bodySmall)
                        Text("Post by ${report.postAuthorName} · ${report.moderationState}", style = MaterialTheme.typography.bodySmall)
                        Text(report.postBody, style = MaterialTheme.typography.bodyMedium)
                        if (report.explanation.isNotBlank()) Text("Report details: ${report.explanation}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(enabled = !state.saving, onClick = { viewModel.reviewPost(report, "restore") }) { Text("Restore") }
                            TextButton(enabled = !state.saving, onClick = { viewModel.reviewPost(report, "keep_hidden") }) { Text("Keep hidden") }
                            TextButton(enabled = !state.saving, onClick = { viewModel.reviewPost(report, "remove") }) { Text("Remove") }
                        }
                    }
                }
            }
            Text("Open appeals (${state.appealQueue.size})", style = MaterialTheme.typography.titleMedium)
            if (state.appealQueue.isEmpty()) Text("No open appeals.", style = MaterialTheme.typography.bodySmall)
            state.appealQueue.forEach { appeal ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("${if (appeal.postId != null) "Post" else "Suspension"} appeal · ${appeal.memberName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("@${appeal.memberUsername}", style = MaterialTheme.typography.bodySmall)
                        appeal.postBody?.let { Text("Post: $it", style = MaterialTheme.typography.bodyMedium) }
                        appeal.suspensionReason?.let { Text("Suspension reason: $it", style = MaterialTheme.typography.bodySmall) }
                        Text(appeal.reason, style = MaterialTheme.typography.bodyMedium)
                        Row {
                            TextButton(enabled = !state.saving, onClick = { viewModel.reviewAppeal(appeal, true) }) { Text("Approve appeal") }
                            TextButton(enabled = !state.saving, onClick = { viewModel.reviewAppeal(appeal, false) }) { Text("Deny appeal") }
                        }
                    }
                }
            }
        }
    }

    suspensionTarget?.let { member ->
        var reason by remember(member.id) { mutableStateOf("") }
        var days by remember(member.id) { mutableStateOf("7") }
        AlertDialog(
            onDismissRequest = { suspensionTarget = null },
            title = { Text("Temporarily suspend ${member.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The account remains available for sign-in, but member actions and messaging are restricted until the suspension ends.")
                    OutlinedTextField(reason, { reason = it.take(500) }, label = { Text("Reason") }, minLines = 3)
                    OutlinedTextField(days, { days = it.filter { character -> character.isDigit() }.take(3) }, label = { Text("Duration in days") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = reason.trim().length >= 10 && (days.toIntOrNull() ?: 0) in 1..365, onClick = {
                    viewModel.suspendMember(member, reason, days.toIntOrNull() ?: 7)
                    suspensionTarget = null
                }) { Text("Suspend") }
            },
            dismissButton = { TextButton(onClick = { suspensionTarget = null }) { Text("Cancel") } },
        )
    }

    permissionTarget?.let { member ->
        AlertDialog(
            onDismissRequest = { permissionTarget = null },
            title = { Text("Individual permissions · ${member.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("These direct grants stay active until removed. Position grants remain managed separately.", style = MaterialTheme.typography.bodySmall)
                    state.permissions.forEach { permission ->
                        val granted = permission.code in member.directPermissionCodes
                        FilterChip(
                            selected = granted,
                            onClick = {
                                permissionTarget = member.copy(
                                    directPermissionCodes = if (granted) member.directPermissionCodes - permission.code
                                    else member.directPermissionCodes + permission.code,
                                )
                                viewModel.setMemberPermission(member, permission, !granted)
                            },
                            label = { Text("${permission.code} · ${permission.description}") },
                            enabled = !state.saving,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { permissionTarget = null }) { Text("Done") } },
        )
    }

    if (suspensionAppealOpen) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { suspensionAppealOpen = false },
            title = { Text("Appeal account suspension") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Explain why the suspension should be lifted. The appeal is sent to authorized moderators.")
                    OutlinedTextField(reason, { reason = it.take(1000) }, label = { Text("Appeal reason") }, minLines = 3, maxLines = 6)
                }
            },
            confirmButton = {
                Button(enabled = !state.saving && reason.trim().length in 10..1000, onClick = {
                    viewModel.submitSuspensionAppeal(reason)
                    suspensionAppealOpen = false
                }) { Text("Submit appeal") }
            },
            dismissButton = { TextButton(onClick = { suspensionAppealOpen = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdminMemberCard(
    member: AdminMember,
    state: AdministrationState,
    onVerify: () -> Unit,
    onSuspend: () -> Unit,
    onLiftSuspension: () -> Unit,
    onAdminRole: (Boolean) -> Unit,
    onPosition: (AdminPosition, Boolean) -> Unit,
    onManagePermissions: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(member.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("@${member.username} · ${member.courseDepartment} · Year ${member.studyYear}", style = MaterialTheme.typography.bodySmall)
            Text("Roles: ${member.roleCodes.ifEmpty { listOf("member") }.joinToString()}", style = MaterialTheme.typography.bodySmall)
            if (member.positionNames.isNotEmpty()) Text("Positions: ${member.positionNames.joinToString()}", style = MaterialTheme.typography.bodySmall)
            if (member.suspensionId != null) {
                Text("Suspended until ${member.suspensionEndsAt.orEmpty().take(10)}: ${member.suspensionReason.orEmpty()}", color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.capabilities.canVerifyAccounts) {
                    TextButton(onClick = onVerify) { Text(if (member.isVerified) "Remove verification" else "Verify account") }
                }
                if (state.capabilities.canSuspendMembers) {
                    TextButton(onClick = if (member.suspensionId == null) onSuspend else onLiftSuspension) {
                        Text(if (member.suspensionId == null) "Suspend" else "Lift suspension")
                    }
                }
            }
            if (state.capabilities.canManageRoles && state.capabilities.isSuperAdmin) {
                FilterChip(
                    selected = "admin" in member.roleCodes,
                    onClick = { onAdminRole("admin" !in member.roleCodes) },
                    label = { Text(if ("admin" in member.roleCodes) "Administrator" else "Assign administrator role") },
                    enabled = !state.saving,
                )
                TextButton(onClick = onManagePermissions) { Text("Individual permissions") }
                state.positions.filter { it.active }.forEach { position ->
                    FilterChip(
                        selected = position.id in member.positionIds,
                        onClick = { onPosition(position, position.id !in member.positionIds) },
                        label = { Text(position.name) },
                        enabled = !state.saving,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminPositionCard(
    position: AdminPosition,
    permissions: List<AdminPermission>,
    saving: Boolean,
    onEdit: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onPermission: (AdminPermission, Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(position.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Switch(checked = position.active, onCheckedChange = onSetActive, enabled = !saving)
            }
            if (position.description.isNotBlank()) Text(position.description, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onEdit) { Text("Edit position") }
            permissions.forEach { permission ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(permission.code, style = MaterialTheme.typography.labelLarge)
                        Text(permission.description, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = permission.code in position.permissionCodes,
                        onCheckedChange = { onPermission(permission, it) },
                        enabled = !saving && position.active,
                    )
                }
            }
        }
    }
}
