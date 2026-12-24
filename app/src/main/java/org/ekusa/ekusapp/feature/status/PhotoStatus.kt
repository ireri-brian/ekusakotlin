package org.ekusa.ekusapp.feature.status

import android.net.Uri
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import org.ekusa.ekusapp.core.design.EkusBrandColors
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
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class StoryViewer(@SerialName("viewer_id") val id: String, @SerialName("full_name") val fullName: String,
    val username: String, @SerialName("viewed_at") val viewedAt: String)

data class PhotoStatusState(val items: List<PhotoStatus> = emptyList(), val saving: Boolean = false, val error: String? = null, val published: Boolean = false, val loading: Boolean = true, val cached: Boolean = false)

@HiltViewModel
class PhotoStatusViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore, private val offline: org.ekusa.ekusapp.core.data.OfflineCache) : ViewModel() {
    private val mutableState = MutableStateFlow(PhotoStatusState())
    val state = mutableState.asStateFlow()
    fun currentUserId(): String? = supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
    init { refresh() }

    fun refresh() = viewModelScope.launch {
        val user = currentUserId() ?: offline.activeUser()
        if (mutableState.value.items.isEmpty()) {
            val saved = offline.read<List<PhotoStatus>>(user, "stories").orEmpty().filter {
                it.createdAt?.let { time -> runCatching { java.time.Instant.parse(time).plusSeconds(86400).isAfter(java.time.Instant.now()) }.getOrDefault(false) } == true
            }
            if (saved.isNotEmpty()) mutableState.value = mutableState.value.copy(items = saved, cached = true)
        }
        if (!offline.isOnline()) {
            mutableState.value = mutableState.value.copy(loading = false)
            return@launch
        }
        try {
            val items = supabase.postgrest.rpc("get_image_statuses").decodeList<PhotoStatus>()
            mutableState.value = mutableState.value.copy(items = items, error = null, loading = false, cached = false)
            offline.write(user, "stories", items)
            viewModelScope.launch { images.prefetch(items.map { it.imageKey }) }
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(loading = false, error = if (mutableState.value.cached) null else error.userMessage("Could not load photo statuses."))
        }
    }

    fun recordView(id: String) = viewModelScope.launch {
        runCatching { supabase.postgrest.rpc("record_story_view", buildJsonObject { put("target_story", id) }) }
    }

    suspend fun viewers(id: String): List<StoryViewer> =
        supabase.postgrest.rpc("get_story_viewers", buildJsonObject { put("target_story", id) }).decodeList<StoryViewer>()

    fun consumePublished() { mutableState.value = mutableState.value.copy(published = false) }

    fun deleteStory(id: String) = viewModelScope.launch {
        val me = currentUserId() ?: return@launch
        try {
            supabase.from("image_statuses").delete { filter { eq("id", id); eq("author_id", me) } }
            offline.remove(me, "stories")
            mutableState.value = mutableState.value.copy(items = mutableState.value.items.filterNot { it.id == id }, error = null)
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(error = error.userMessage("Could not delete story."))
        }
    }

    fun publish(uri: Uri) = viewModelScope.launch {
        val author = supabase.auth.currentSessionOrNull()?.user?.id
        if (author == null) {
            mutableState.value = mutableState.value.copy(error = "Please sign in again to share a story.")
            return@launch
        }
        mutableState.value = mutableState.value.copy(saving = true, error = null, published = false)
        try {
            val key = images.upload(uri)
            supabase.from("image_statuses").insert(buildJsonObject { put("author_id", author); put("image_object_key", key) })
            mutableState.value = mutableState.value.copy(saving = false, published = true)
            refresh()
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not share status."))
        }
    }
}


@Composable
fun PhotoStatusStrip(viewModel: PhotoStatusViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    org.ekusa.ekusapp.core.network.RefreshOnReconnect { viewModel.refresh() }
    var composing by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<PhotoStatus?>(null) }
    var viewersFor by remember { mutableStateOf<PhotoStatus?>(null) }
    var deleting by remember { mutableStateOf<PhotoStatus?>(null) }
    val me = viewModel.currentUserId()
    val groups = state.items.groupBy { it.authorId }.toList().sortedByDescending { it.first == me }.toMap()
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.refresh() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Stories", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text("24 hours", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.loading && state.items.isEmpty()) org.ekusa.ekusapp.core.design.StorySkeleton()
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (me == null || !groups.containsKey(me)) item {
                Column(Modifier.width(74.dp).clickable { composing = true }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(68.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                        Text("+", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text("Your story", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            items(groups.values.toList(), key = { it.first().authorId }) { group ->
                val status = group.first()
                Column(Modifier.width(74.dp).clickable { viewing = status }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box {
                      Box(
                        Modifier.size(68.dp).border(3.dp, Brush.sweepGradient(EkusBrandColors.loginGradient), CircleShape).padding(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        RemoteImage(status.imageKey, Modifier.size(58.dp).clip(CircleShape), "Story by ${status.fullName}", ContentScale.Crop, showStatus = true)
                      }
                      if (status.authorId == me) Box(
                          Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape)
                              .background(MaterialTheme.colorScheme.primary).clickable { composing = true },
                          contentAlignment = Alignment.Center,
                      ) { Text("+", color = MaterialTheme.colorScheme.onPrimary) }
                    }
                    Text(if (status.authorId == me) "Your story" else status.fullName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
    if (composing) AlertDialog(
        onDismissRequest = { if (!state.saving) composing = false },
        title = { Text("Share a story") },
        text = { Column { InstantComposer(viewModel, onPublished = { composing = false }) } },
        confirmButton = {},
        dismissButton = { TextButton(enabled = !state.saving, onClick = { composing = false }) { Text("Cancel") } },
    )
    viewing?.let { first ->
        val stories = groups.values.flatten()
        var index by remember(first.id) { mutableStateOf(stories.indexOfFirst { it.id == first.id }.coerceAtLeast(0)) }
        val status = stories.getOrNull(index) ?: first
        LaunchedEffect(status.id) { if (status.authorId != me) viewModel.recordView(status.id) }
        val progress = remember { Animatable(0f) }
        LaunchedEffect(index) {
            progress.snapTo(0f)
            if (org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) {
                progress.snapTo(1f)
                kotlinx.coroutines.delay(8000)
            } else progress.animateTo(1f, tween(8000, easing = LinearEasing))
            if (index < stories.lastIndex) index++ else viewing = null
        }
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().background(Color(0xFF101116)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    stories.forEachIndexed { storyIndex, _ ->
                        Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.DarkGray)) {
                            Box(Modifier.fillMaxWidth(when { storyIndex < index -> 1f; storyIndex == index -> progress.value; else -> 0f })
                                .height(3.dp).background(Color.White))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(status.fullName, color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    if (status.authorId == me) {
                        TextButton(onClick = { viewersFor = status }) { Text("Viewers", color = Color.White) }
                        TextButton(onClick = { deleting = status }) { Text("Delete", color = Color.White) }
                    }
                    TextButton(onClick = { viewing = null }) { Text("Close", color = Color.White) }
                }
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)).pointerInput(index, stories.size) {
                    detectTapGestures { position ->
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        if (position.x < size.width / 2f) {
                            if (index > 0) index--
                        } else {
                            if (index < stories.lastIndex) index++ else viewing = null
                        }
                    }
                }.pointerInput(index, stories.size) {
                    var distance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { distance = 0f },
                        onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
                        onDragEnd = {
                            if (distance < -48.dp.toPx()) {
                                if (index < stories.lastIndex) index++ else viewing = null
                            } else if (distance > 48.dp.toPx() && index > 0) index--
                        },
                    )
                }, contentAlignment = Alignment.Center) {
                    if (org.ekusa.ekusapp.core.design.ThemePreference.reducedMotion) {
                        RemoteImage(status.imageKey, Modifier.fillMaxSize(), "Story by ${status.fullName}", showStatus = true)
                    } else AnimatedContent(targetState = status, label = "Story transition", transitionSpec = {
                        val forward = stories.indexOfFirst { it.id == targetState.id } >= stories.indexOfFirst { it.id == initialState.id }
                        slideInHorizontally(animationSpec = tween(260)) { if (forward) it else -it } togetherWith
                            slideOutHorizontally(animationSpec = tween(260)) { if (forward) -it else it }
                    }) { story ->
                        RemoteImage(story.imageKey, Modifier.fillMaxSize(), "Story by ${story.fullName}", showStatus = true)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    androidx.compose.material3.TextButton(enabled = index > 0, onClick = { index-- }) { Text("Previous", color = Color.White) }
                    Text("Story · 24 hours", color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
                    androidx.compose.material3.TextButton(onClick = { if (index < stories.lastIndex) index++ else viewing = null }) { Text("Next", color = Color.White) }
                }
            }
        }
    }
    viewersFor?.let { story ->
        var viewers by remember(story.id) { mutableStateOf<List<StoryViewer>?>(null) }
        var failed by remember(story.id) { mutableStateOf(false) }
        LaunchedEffect(story.id) {
            try { viewers = viewModel.viewers(story.id) } catch (_: Exception) { failed = true }
        }
        AlertDialog(onDismissRequest = { viewersFor = null }, title = { Text("Story viewers") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    when {
                        failed -> Text("Could not load viewers.")
                        viewers == null -> Text("Loading…")
                        viewers!!.isEmpty() -> Text("No viewers yet.")
                        else -> viewers!!.forEach { Text("${it.fullName} · @${it.username}", Modifier.padding(6.dp)) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { viewersFor = null }) { Text("Close") } })
    }
    deleting?.let { story ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete your story?") },
            confirmButton = { TextButton(onClick = { viewModel.deleteStory(story.id); deleting = null; viewing = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
}
