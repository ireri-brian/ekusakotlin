package org.ekusa.ekusapp.feature.messaging

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.ekusa.ekusapp.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

@Serializable
private data class VoiceUpload(val key: String)

@Singleton
class VoiceStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
) {
    private fun connection(query: String): HttpURLConnection {
        val token = supabase.auth.currentSessionOrNull()?.accessToken ?: error("Please sign in again.")
        return (URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/functions/v1/media-voice$query").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            connectTimeout = 15000
            readTimeout = 30000
        }
    }

    suspend fun upload(file: File, conversation: String): String = withContext(Dispatchers.IO) {
        require(file.length() in 1..2097152) { "Voice messages must be under 2 MB." }
        val request = connection("?conversation=" + URLEncoder.encode(conversation, "UTF-8"))
        try {
            request.requestMethod = "POST"
            request.doOutput = true
            request.setRequestProperty("Content-Type", "audio/mp4")
            request.setFixedLengthStreamingMode(file.length())
            request.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
            check(request.responseCode in 200..299) { "Could not upload voice message." }
            Json.decodeFromString<VoiceUpload>(request.inputStream.bufferedReader().use { it.readText() }).key
        } finally { request.disconnect() }
    }

    suspend fun download(key: String): File = withContext(Dispatchers.IO) {
        val request = connection("?key=" + URLEncoder.encode(key, "UTF-8"))
        val file = File.createTempFile("voice_play_", ".m4a", context.cacheDir)
        try {
            check(request.responseCode in 200..299) { "Voice message unavailable." }
            request.inputStream.use { input -> file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 2097152)
                    output.write(buffer, 0, count)
                }
            } }
            file
        } catch (error: Exception) { file.delete(); throw error }
        finally { request.disconnect() }
    }
}
