package org.ekusa.ekusapp.feature.status

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.ekusa.ekusapp.core.media.ImagePickerButton
import org.ekusa.ekusapp.core.media.ImageStore
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.network.userMessage
import javax.inject.Inject

@Serializable
data class PhotoStatus(
    val id: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("image_object_key") val imageKey: String,
)

data class PhotoStatusState(val items: List<PhotoStatus> = emptyList(), val saving: Boolean = false, val error: String? = null)

@HiltViewModel
class PhotoStatusViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore) : ViewModel() {
    private val mutableState = MutableStateFlow(PhotoStatusState())
    val state = mutableState.asStateFlow()
    init { refresh() }

    fun refresh() = viewModelScope.launch {
        try {
            val items = supabase.postgrest.rpc("get_image_statuses").decodeList<PhotoStatus>()
            mutableState.value = mutableState.value.copy(items = items, error = null)
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(error = error.userMessage("Could not load photo statuses."))
        }
    }

    fun publish(uri: Uri) = viewModelScope.launch {
        val author = supabase.auth.currentSessionOrNull()?.user?.id ?: return@launch
        mutableState.value = mutableState.value.copy(saving = true, error = null)
        try {
            val key = images.upload(uri)
            supabase.from("image_statuses").insert(buildJsonObject { put("author_id", author); put("image_object_key", key) })
            mutableState.value = mutableState.value.copy(saving = false)
            refresh()
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not share status."))
        }
    }
}

@Composable
fun PhotoStatusStrip(viewModel: PhotoStatusViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Uri?>(null) }
    var composing by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<PhotoStatus?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Photo status", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TextButton(onClick = { composing = true }) { Text("+ Add status") } }
            items(state.items, key = { it.id }) { status ->
                Column(Modifier.width(90.dp)) {
                    RemoteImage(status.imageKey, Modifier.width(90.dp).height(72.dp), "Status by ${status.fullName}")
                    TextButton(onClick = { viewing = status }) { Text(status.fullName, maxLines = 1) }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (composing) AlertDialog(
        onDismissRequest = { if (!state.saving) { composing = false; selected = null } },
        title = { Text("Share a photo status") },
        text = { Column { Text("Visible for 24 hours. Maximum 4 MB."); ImagePickerButton(selected, { selected = it }, !state.saving) } },
        confirmButton = { Button(enabled = selected != null && !state.saving, onClick = {
            selected?.let { viewModel.publish(it) }
            composing = false
            selected = null
        }) { Text("Share") } },
        dismissButton = { TextButton(onClick = { composing = false; selected = null }) { Text("Cancel") } },
    )
    viewing?.let { status -> AlertDialog(
        onDismissRequest = { viewing = null },
        title = { Text(status.fullName) },
        text = { RemoteImage(status.imageKey, Modifier.fillMaxWidth().height(360.dp), "Photo status") },
        confirmButton = { TextButton(onClick = { viewing = null }) { Text("Close") } },
    ) }
}
