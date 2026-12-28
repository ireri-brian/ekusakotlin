package org.ekusa.ekusapp.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.net.Uri
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.ekusa.ekusapp.BuildConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

const val IMAGE_LIMIT = 4 * 1024 * 1024

@Serializable
data class ImageLink(@SerialName("target_id") val targetId: String, @SerialName("object_key") val objectKey: String)

@Serializable
private data class UploadResult(val key: String)

@Singleton
class ImageStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
    private val offline: org.ekusa.ekusapp.core.data.OfflineCache,
) {
    // Shared across every RemoteImage instance so paging away and back does not download or decode again.
    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private fun connection(suffix: String): HttpURLConnection {
        val token = supabase.auth.currentSessionOrNull()?.accessToken ?: error("Please sign in again.")
        return (URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/functions/v1/media-images$suffix").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            connectTimeout = 15000
            readTimeout = 30000
        }
    }

    suspend fun upload(uri: Uri): String = withContext(Dispatchers.IO) {
        val type = if (uri.scheme == "file" && uri.path?.endsWith(".jpg") == true) "image/jpeg"
            else context.contentResolver.getType(uri) ?: error("Could not identify this image.")
        require(type in setOf("image/jpeg", "image/png", "image/webp")) { "Choose a JPEG, PNG, or WebP image." }
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= IMAGE_LIMIT) { "Images must be 4 MB or smaller." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("Could not open this image.")
        require(bytes.isNotEmpty()) { "This image is empty." }
        val request = connection("")
        try {
            request.requestMethod = "POST"
            request.doOutput = true
            request.setRequestProperty("Content-Type", type)
            request.setFixedLengthStreamingMode(bytes.size)
            request.outputStream.use { it.write(bytes) }
            check(request.responseCode in 200..299) { "Could not upload the image. Please try again." }
            Json.decodeFromString<UploadResult>(request.inputStream.bufferedReader().use { it.readText() }).key
        } finally { request.disconnect() }
    }

    suspend fun bitmap(key: String): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(memory) { memory.get(key) }?.let { return@withContext it }
        val user = supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
        val cacheKey = "image:$key"
        // Read the encrypted disk cache first even online. Cached media remains stable across navigation.
        val cached = offline.get(user, cacheKey)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        if (cached != null) {
            synchronized(memory) { memory.put(key, cached) }
            return@withContext cached
        }
        if (!org.ekusa.ekusapp.core.network.hasInternetConnection(context)) return@withContext null
        val downloaded = fetchBitmap("?key=" + URLEncoder.encode(key, "UTF-8"), user, cacheKey)
        if (downloaded != null) synchronized(memory) { memory.put(key, downloaded) }
        downloaded
    }

    /** Public and private images use the same encrypted, account-scoped cache. */
    suspend fun publicBitmap(key: String): Bitmap? = bitmap(key)

    /** Warm a bounded set of authorized, ordinary images for later offline viewing. */
    suspend fun prefetch(keys: Collection<String>) = withContext(Dispatchers.IO) {
        val user = supabase.auth.currentSessionOrNull()?.user?.id ?: return@withContext
        val permits = Semaphore(3)
        coroutineScope {
            keys.distinct().take(20).forEach { key ->
                launch {
                    permits.withPermit {
                        if (offline.get(user, "image:$key") == null) {
                            try { bitmap(key) } catch (error: kotlinx.coroutines.CancellationException) {
                                throw error
                            } catch (_: Exception) { }
                        }
                    }
                }
            }
        }
    }

    suspend fun openOnce(messageId: String): Bitmap? = fetchBitmap("?once=" + URLEncoder.encode(messageId, "UTF-8"))

    fun clearMemory() = synchronized(memory) { memory.evictAll() }

    private suspend fun fetchBitmap(query: String, cacheUser: String? = null, cacheKey: String? = null): Bitmap? = withContext(Dispatchers.IO) {
        val request = connection(query)
        try {
            val status = request.responseCode
            if (status !in 200..299) {
                android.util.Log.w("ImageStore", "Media download failed: HTTP $status")
                return@withContext null
            }
            val bytes = request.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) {
                android.util.Log.w("ImageStore", "Media download returned empty body")
                return@withContext null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                android.util.Log.w("ImageStore", "Media download was not a decodable image (${bytes.size} bytes)")
                if (cacheKey != null) offline.remove(cacheUser, cacheKey)
                return@withContext null
            }
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            if (decoded != null && cacheKey != null && bytes.size <= IMAGE_LIMIT) offline.put(cacheUser, cacheKey, bytes)
            decoded
        } finally { request.disconnect() }
    }

    suspend fun links(kind: String, ids: List<String>): Map<String, String> {
        if (ids.isEmpty()) return emptyMap()
        return supabase.postgrest.rpc("get_image_links", buildJsonObject {
            put("target_kind", kind)
            putJsonArray("target_ids") { ids.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
        }).decodeList<ImageLink>().associate { it.targetId to it.objectKey }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ImageStoreEntryPoint { fun imageStore(): ImageStore }

fun imageStore(context: Context): ImageStore = EntryPointAccessors.fromApplication(
    context.applicationContext, ImageStoreEntryPoint::class.java,
).imageStore()
