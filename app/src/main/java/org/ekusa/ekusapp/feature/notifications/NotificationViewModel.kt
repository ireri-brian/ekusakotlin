package org.ekusa.ekusapp.feature.notifications

import org.ekusa.ekusapp.core.network.userMessage

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import io.github.jan.supabase.auth.auth
import org.ekusa.ekusapp.core.data.OfflineCache
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

data class NotificationCenterState(
    val loading: Boolean = true,
    val cached: Boolean = false,
    val saving: Boolean = false,
    val notifications: List<NotificationEntry> = emptyList(),
    val preferences: NotificationPreferences = NotificationPreferences(),
    val error: String? = null,
    val info: String? = null,
)

@HiltViewModel
class NotificationViewModel @Inject constructor(
    private val supabase: SupabaseClient,
    private val offline: OfflineCache,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val mutableState = MutableStateFlow(NotificationCenterState())
    val state: StateFlow<NotificationCenterState> = mutableState.asStateFlow()
    private val pushPreferences = context.getSharedPreferences(EkusaFirebaseMessagingService.PREFERENCES, Context.MODE_PRIVATE)
    private val installationListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == EkusaFirebaseMessagingService.INSTALLATION_ID && canUsePush()) {
            pushPreferences.getString(EkusaFirebaseMessagingService.INSTALLATION_ID, null)?.let(::uploadInstallationId)
        }
    }

    init { pushPreferences.registerOnSharedPreferenceChangeListener(installationListener) }

    fun refresh() {
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            val user = supabase.auth.currentSessionOrNull()?.user?.id ?: offline.activeUser()
            if (mutableState.value.notifications.isEmpty()) {
                offline.read<List<NotificationEntry>>(user, "notifications")?.let {
                    mutableState.value = mutableState.value.copy(notifications = it, cached = true)
                }
            }
            if (!offline.isOnline()) {
                mutableState.value = mutableState.value.copy(loading = false,
                    error = if (mutableState.value.cached) null else "Connect to the internet to load notifications.")
                return@launch
            }
            try {
                val items = supabase.postgrest.rpc("get_my_notifications").decodeList<NotificationEntry>()
                val preferences = supabase.postgrest.rpc("get_my_notification_preferences").decodeSingle<NotificationPreferences>()
                mutableState.value = mutableState.value.copy(loading = false, notifications = items, preferences = preferences, cached = false)
                offline.write(user, "notifications", items)
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = if (mutableState.value.cached) null else error.userMessage("Could not load notifications."))
            }
        }
    }

    fun registerPushInstallation() {
        if (!canUsePush()) {
            mutableState.value = mutableState.value.copy(info = "Allow notifications to register this device for push.")
            return
        }
        if (FirebaseApp.getApps(context).isEmpty()) {
            mutableState.value = mutableState.value.copy(info = "Firebase is not configured yet. Your in-app notifications still work.")
            return
        }
        FirebaseMessaging.getInstance().register().addOnCompleteListener { registration ->
            if (!registration.isSuccessful) {
                mutableState.value = mutableState.value.copy(info = "Could not register for push notifications yet.")
                return@addOnCompleteListener
            }
        }
    }

    private fun uploadInstallationId(installationId: String) {
        if (!canUsePush()) return
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc("register_push_installation", buildJsonObject {
                    put("target_installation_id", installationId)
                })
                mutableState.value = mutableState.value.copy(info = "This device is registered for push notifications.")
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not save this device registration."))
            }
        }
    }

    private fun canUsePush(): Boolean = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun savePreferences(preferences: NotificationPreferences) {
        if (!preferences.quietStart.matches(Regex("^([01]\\d|2[0-3]):[0-5]\\d$")) ||
            !preferences.quietEnd.matches(Regex("^([01]\\d|2[0-3]):[0-5]\\d$"))) {
            mutableState.value = mutableState.value.copy(error = "Quiet-hour times must use 24-hour HH:mm format.")
            return
        }
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true, error = null, info = null)
            try {
                supabase.postgrest.rpc("save_my_notification_preferences", buildJsonObject {
                    put("should_push", preferences.pushEnabled)
                    put("announcements", preferences.announcementsEnabled)
                    put("social", preferences.socialEnabled)
                    put("messages", preferences.messagesEnabled)
                    put("system_notifications", preferences.systemEnabled)
                    put("quiet_enabled", preferences.quietHoursEnabled)
                    put("quiet_from", preferences.quietStart)
                    put("quiet_until", preferences.quietEnd)
                    put("timezone_code", preferences.timezoneName)
                })
                mutableState.value = mutableState.value.copy(saving = false, preferences = preferences, info = "Notification settings saved.")
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(saving = false, error = error.userMessage("Could not save notification settings."))
            }
        }
    }

    fun markRead(item: NotificationEntry) {
        if (item.readAt != null) return
        mutableState.value = mutableState.value.copy(notifications = mutableState.value.notifications.map {
            if (it.id == item.id) it.copy(readAt = "pending") else it
        })
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc("mark_notification_read", buildJsonObject { put("target_notification", item.id) })
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not mark notification as read."))
            }
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            try {
                supabase.postgrest.rpc("mark_all_notifications_read")
                mutableState.value = mutableState.value.copy(notifications = mutableState.value.notifications.map { it.copy(readAt = it.readAt ?: "pending") })
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.userMessage("Could not mark notifications as read."))
            }
        }
    }

    override fun onCleared() {
        pushPreferences.unregisterOnSharedPreferenceChangeListener(installationListener)
        super.onCleared()
    }
}
