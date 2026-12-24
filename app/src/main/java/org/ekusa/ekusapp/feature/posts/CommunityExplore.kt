package org.ekusa.ekusapp.feature.posts

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.ekusa.ekusapp.core.media.ImageStore
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.feature.membership.MemberProfile
import javax.inject.Inject

@Serializable
data class CollectionPost(@SerialName("post_id") val id: String, val body: String, @SerialName("full_name") val fullName: String)

@Serializable
private data class DetailPost(val id: String, val body: String)
@Serializable
private data class DetailAnnouncement(val id: String, val title: String, val body: String,
    @SerialName("event_starts_at") val starts: String? = null, @SerialName("event_location") val location: String? = null)

data class ExploreState(
    val query: String = "", val results: List<CommunityResult> = emptyList(),
    val loading: Boolean = false, val collections: List<SavedCollection> = emptyList(),
    val collectionPosts: List<CollectionPost> = emptyList(), val error: String? = null,
)

@HiltViewModel
class CommunityExploreViewModel @Inject constructor(private val supabase: SupabaseClient, private val images: ImageStore) : ViewModel() {
    private val mutable = MutableStateFlow(ExploreState())
    val state = mutable.asStateFlow()
    private var searchJob: Job? = null
    fun search(text: String) {
        mutable.value = mutable.value.copy(query = text, results = emptyList(), error = null, loading = false)
        searchJob?.cancel()
        if (text.trim().length < 2) return
        searchJob = viewModelScope.launch {
            delay(300)
            mutable.value = mutable.value.copy(loading = true)
            try {
                val results = supabase.postgrest.rpc("search_community", buildJsonObject { put("search_text", text.trim()) })
                    .decodeList<CommunityResult>()
                mutable.value = mutable.value.copy(loading = false, results = results)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { mutable.value = mutable.value.copy(loading = false, error = "Could not search the community.") }
        }
    }
    fun collections() = viewModelScope.launch {
        val me = supabase.auth.currentSessionOrNull()?.user?.id ?: return@launch
        try {
            val rows = supabase.from("saved_collections").select(Columns.list("id", "name")) {
                filter { eq("owner_id", me) }
            }.decodeList<SavedCollection>()
            mutable.value = mutable.value.copy(collections = rows, error = null)
        } catch (_: Exception) { mutable.value = mutable.value.copy(error = "Could not load collections.") }
    }
    fun openCollection(id: String) = viewModelScope.launch {
        mutable.value = mutable.value.copy(collectionPosts = emptyList(), error = null)
        try {
            val posts = supabase.postgrest.rpc("get_collection_posts", buildJsonObject { put("target_collection", id) })
                .decodeList<CollectionPost>()
            mutable.value = mutable.value.copy(collectionPosts = posts)
        } catch (_: Exception) { mutable.value = mutable.value.copy(error = "Could not load saved posts.") }
    }
    fun removeFromCollection(collectionId: String, postId: String) = viewModelScope.launch {
        try {
            supabase.from("saved_collection_posts").delete {
                filter { eq("collection_id", collectionId); eq("post_id", postId) }
            }
            openCollection(collectionId)
        } catch (_: Exception) { mutable.value = mutable.value.copy(error = "Could not remove saved post.") }
    }
    fun deleteCollection(id: String) = viewModelScope.launch {
        try {
            supabase.from("saved_collections").delete { filter { eq("id", id) } }
            collections()
        } catch (_: Exception) { mutable.value = mutable.value.copy(error = "Could not delete collection.") }
    }
    suspend fun detail(result: CommunityResult): Pair<String, String?> = when (result.kind) {
        "member" -> {
            val member = supabase.postgrest.rpc("search_member_directory", buildJsonObject {
                put("search_text", result.subtitle); put("page_size", 80)
            }).decodeList<MemberProfile>().firstOrNull { it.id == result.id }
            (member?.let { "${it.courseDepartment} · Year ${it.studyYear}\n${it.bio}" } ?: "Profile unavailable") to
                images.links("profile", listOf(result.id))[result.id]
        }
        "post" -> {
            val post = supabase.from("posts").select(Columns.list("id", "body")) { filter { eq("id", result.id) } }.decodeSingle<DetailPost>()
            post.body to images.links("post", listOf(result.id))[result.id]
        }
        else -> {
            val item = supabase.from("announcements").select(Columns.list("id", "title", "body", "event_starts_at", "event_location")) {
                filter { eq("id", result.id) }
            }.decodeSingle<DetailAnnouncement>()
            listOfNotNull(item.body, item.starts, item.location).joinToString("\n") to
                images.links("announcement", listOf(result.id))[result.id]
        }
    }
}

@Composable
fun CommunitySearchScreen(onBack: () -> Unit, viewModel: CommunityExploreViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<CommunityResult?>(null) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Text("Search community", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(state.query, viewModel::search, Modifier.fillMaxWidth(), label = { Text("Students, posts, events or announcements") }, singleLine = true)
        if (state.loading) CircularProgressIndicator()
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.query.trim().length >= 2 && !state.loading && state.results.isEmpty() && state.error == null) Text("No results found.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.results, key = { it.kind + it.id }) { result ->
                Card(Modifier.fillMaxWidth().clickable { selected = result }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(result.kind.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        Text(result.title, fontWeight = FontWeight.SemiBold)
                        Text(result.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
            }
        }
    }
    selected?.let { result ->
        var detail by remember(result) { mutableStateOf<Pair<String, String?>?>(null) }
        var failed by remember(result) { mutableStateOf(false) }
        LaunchedEffect(result) {
            try { detail = viewModel.detail(result) } catch (_: Exception) { failed = true }
        }
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(result.title) }, text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    failed -> Text("This result is unavailable.")
                    detail == null -> Text("Loading…")
                    else -> {
                        detail?.second?.let { RemoteImage(it, Modifier.fillMaxWidth().height(160.dp)) }
                        Text(detail?.first.orEmpty())
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } })
    }
}

@Composable
fun SavedCollectionsScreen(onBack: () -> Unit, viewModel: CommunityExploreViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<SavedCollection?>(null) }
    var delete by remember { mutableStateOf<SavedCollection?>(null) }
    LaunchedEffect(Unit) { viewModel.collections() }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { if (selected == null) onBack() else selected = null }) { Text("Back") }
        Text(selected?.name ?: "Saved collections", style = MaterialTheme.typography.headlineSmall)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (selected == null) {
            if (state.collections.isEmpty()) Text("Save a post to a collection from its options menu.")
            LazyColumn {
                items(state.collections, key = { it.id }) { collection ->
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(collection.name, Modifier.weight(1f).clickable {
                            selected = collection; viewModel.openCollection(collection.id)
                        })
                        TextButton(onClick = { delete = collection }) { Text("Delete") }
                    }
                }
            }
        } else {
            if (state.collectionPosts.isEmpty()) Text("No available posts in this collection.")
            LazyColumn {
                items(state.collectionPosts, key = { it.id }) { post ->
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(post.fullName, fontWeight = FontWeight.Bold)
                        Text(post.body)
                        TextButton(onClick = { selected?.let { viewModel.removeFromCollection(it.id, post.id) } }) { Text("Remove") }
                    }
                }
            }
        }
    }
    delete?.let { collection ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text("Delete ${collection.name}?") },
            text = { Text("The posts themselves will remain in the feed.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteCollection(collection.id); delete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } })
    }
}
