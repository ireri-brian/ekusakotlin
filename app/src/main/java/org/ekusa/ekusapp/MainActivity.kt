package org.ekusa.ekusapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.handleDeeplinks
import javax.inject.Inject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.ekusa.ekusapp.navigation.EkusApp
import org.ekusa.ekusapp.core.design.EkusTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var supabase: SupabaseClient

    var pendingNotificationId by mutableStateOf<String?>(null)
        private set
    var pendingAuthMessage by mutableStateOf<String?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingNotificationId = intent.getStringExtra("notification_id")
        handleAuthDeepLink(intent)
        setContent { EkusTheme { EkusApp() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingNotificationId = intent.getStringExtra("notification_id")
        handleAuthDeepLink(intent)
    }

    private fun handleAuthDeepLink(incomingIntent: android.content.Intent) {
        if (incomingIntent.data?.scheme != "org.ekusa.ekusapp" || incomingIntent.data?.host != "auth") return
        supabase.handleDeeplinks(
            intent = incomingIntent,
            onSessionSuccess = { pendingAuthMessage = "Email confirmed. You’re signed in to EKUSApp." },
            onError = { pendingAuthMessage = "We couldn’t verify that link. Please request a new confirmation email." },
        )
    }

    fun clearPendingNotification() {
        pendingNotificationId = null
    }

    fun clearPendingAuthMessage() {
        pendingAuthMessage = null
    }
}
