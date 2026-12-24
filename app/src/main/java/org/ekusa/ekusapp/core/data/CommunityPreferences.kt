package org.ekusa.ekusapp.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Short-lived, account-scoped snapshots of public community content only. */
@Singleton
class CommunityCache @Inject constructor(@ApplicationContext private val context: Context) {
    val json = Json { ignoreUnknownKeys = true }
    private val prefs get() = context.getSharedPreferences("community_cache", Context.MODE_PRIVATE)
    inline fun <reified T> read(user: String?, key: String): T? {
        if (user == null) return null
        val entry = entry(user, key) ?: return null
        return runCatching { json.decodeFromString<T>(entry) }.getOrNull()
    }
    fun entry(user: String, key: String): String? {
        val p = prefs
        val name = "$user:$key"
        if (System.currentTimeMillis() - p.getLong("$name:time", 0) !in 0..21_600_000L) return null
        return p.getString(name, null)
    }
    inline fun <reified T> write(user: String?, key: String, value: T) {
        if (user != null) runCatching { put(user, key, json.encodeToString(value)) }
    }
    fun put(user: String, key: String, value: String) {
        prefs.edit().putString("$user:$key", value).putLong("$user:$key:time", System.currentTimeMillis()).apply()
    }
    fun clear() {
        prefs.edit().clear().apply()
        java.io.File(context.cacheDir, "community_public_images").deleteRecursively()
    }
}

object InterestPreferences {
    val choices = listOf("Academics", "Events", "Sports", "Clubs", "Welfare", "Opportunities")
    fun get(context: Context, user: String): Set<String>? {
        val prefs = context.getSharedPreferences("interests", Context.MODE_PRIVATE)
        return if (prefs.contains(user)) prefs.getStringSet(user, emptySet())?.toSet() else null
    }
    fun save(context: Context, user: String, interests: Set<String>) {
        context.getSharedPreferences("interests", Context.MODE_PRIVATE).edit().putStringSet(user, interests.toSet()).apply()
    }
}
