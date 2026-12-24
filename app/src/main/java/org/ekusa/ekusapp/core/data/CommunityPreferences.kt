package org.ekusa.ekusapp.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Account-scoped encrypted snapshots for recently viewed content. */
@Singleton
class CommunityCache @Inject constructor(@PublishedApi internal val offline: OfflineCache) {
    inline fun <reified T> read(user: String?, key: String): T? = offline.read(user, "community:$key")
    inline fun <reified T> write(user: String?, key: String, value: T) = offline.write(user, "community:$key", value)
    fun invalidate() { offline.clearContent() }
    fun clear() { offline.clear() }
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
