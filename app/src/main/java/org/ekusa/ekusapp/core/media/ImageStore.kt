package org.ekusa.ekusapp.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
) {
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

    suspend fun bitmap(key: String): Bitmap? = fetchBitmap("?key=" + URLEncoder.encode(key, "UTF-8"))

    /** Only call for published community images. Never used for private or view-once media. */
    suspend fun publicBitmap(key: String): Bitmap? = withContext(Dispatchers.IO) {
        val user = supabase.auth.currentSessionOrNull()?.user?.id ?: return@withContext bitmap(key)
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val dir = java.io.File(context.cacheDir, "community_public_images/$user").apply { mkdirs() }
        val file = java.io.File(dir, "$hash.jpg")
        if (file.exists() && System.currentTimeMillis() - file.lastModified() in 0..21_600_000L) {
            BitmapFactory.decodeFile(file.path)?.let { return@withContext it }
        }
        val image = bitmap(key) ?: return@withContext null
        runCatching {
            file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(100)?.forEach { it.delete() }
        }
        image
    }

    suspend fun openOnce(messageId: String): Bitmap? = fetchBitmap("?once=" + URLEncoder.encode(messageId, "UTF-8"))

    private suspend fun fetchBitmap(query: String): Bitmap? = withContext(Dispatchers.IO) {
        val request = connection(query)
        try {
            val status = request.responseCode
            if (status !in 200..299) {
                android.util.Log.w("ImageStore", "Media download failed: HTTP $status")
                return@withContext null
            }
            val bytes = request.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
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
