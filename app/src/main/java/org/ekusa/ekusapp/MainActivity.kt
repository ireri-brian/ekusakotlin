package org.ekusa.ekusapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import org.ekusa.ekusapp.navigation.EkusApp
import org.ekusa.ekusapp.core.design.EkusTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    var pendingNotificationId by mutableStateOf<String?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingNotificationId = intent.getStringExtra("notification_id")
        setContent { EkusTheme { EkusApp() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingNotificationId = intent.getStringExtra("notification_id")
    }

    fun clearPendingNotification() {
        pendingNotificationId = null
    }
}
