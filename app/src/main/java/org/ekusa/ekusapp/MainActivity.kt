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
import org.ekusa.ekusapp.core.update.UpdateNotice
import org.ekusa.ekusapp.core.design.EkusTheme
import org.ekusa.ekusapp.core.design.EkusLoadingIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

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
        setContent {
            EkusTheme {
                var showingLaunch by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(1200)
                    showingLaunch = false
                }
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    EkusApp()
                    if (!showingLaunch) UpdateNotice()
                    if (showingLaunch) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            EkusLoadingIndicator(message = "Growing into greatness")
                        }
                    }
                }
            }
        }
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
        )
    }

    fun clearPendingNotification() {
        pendingNotificationId = null
    }

    fun clearPendingAuthMessage() {
        pendingAuthMessage = null
    }
}
