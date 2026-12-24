package org.ekusa.ekusapp.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ekusa.ekusapp.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class AvailableUpdate(val code: Int, val tag: String)

private suspend fun latestUpdate(): AvailableUpdate? = withContext(Dispatchers.IO) {
    val connection = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases/latest")
        .openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "EKUSApp")
        check(connection.responseCode == 200) { "Update service unavailable." }
        val release = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        val assets = release.getJSONArray("assets")
        val pattern = Regex("ekusapp-([0-9]+)\\.apk")
        val code = (0 until assets.length()).mapNotNull { i ->
            pattern.matchEntire(assets.getJSONObject(i).getString("name"))?.groupValues?.get(1)?.toIntOrNull()
        }.maxOrNull()
        code?.takeIf { it > BuildConfig.VERSION_CODE }?.let { AvailableUpdate(it, release.getString("tag_name")) }
    } finally { connection.disconnect() }
}

private fun openUpdate(context: Context, update: AvailableUpdate) {
    val url = "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases/download/${Uri.encode(update.tag)}/ekusapp-${update.code}.apk"
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

@Composable
fun UpdateNotice() {
    if (BuildConfig.DEBUG) return
    val context = LocalContext.current
    var update by remember { mutableStateOf<AvailableUpdate?>(null) }
    LaunchedEffect(Unit) { update = runCatching { latestUpdate() }.getOrNull() }
    update?.let { current ->
        AlertDialog(onDismissRequest = { update = null }, title = { Text("Update available") },
            text = { Text("EKUSApp ${current.tag} is ready to download.") },
            confirmButton = { TextButton(onClick = { update = null; openUpdate(context, current) }) { Text("Download update") } },
            dismissButton = { TextButton(onClick = { update = null }) { Text("Later") } })
    }
}

@Composable
fun AppVersionSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<AvailableUpdate?>(null) }
    Text("Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}")
    Text("Revision ${BuildConfig.BUILD_REVISION}", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
    if (BuildConfig.DEBUG) {
        Text("Install a signed release to enable updates.")
        return
    }
    TextButton(enabled = !checking, onClick = {
        checking = true
        scope.launch {
            val result = runCatching { latestUpdate() }
            available = result.getOrNull()
            message = when {
                result.isFailure -> "Could not check for updates. Try again later."
                available != null -> "An update is available."
                else -> "No newer published build found."
            }
            checking = false
        }
    }) { Text(if (checking) "Checking…" else "Check for updates") }
    message?.let { Text(it) }
    available?.let { update -> TextButton(onClick = { openUpdate(context, update) }) { Text("Download update") } }
}

