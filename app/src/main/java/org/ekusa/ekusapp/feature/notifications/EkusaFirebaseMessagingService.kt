package org.ekusa.ekusapp.feature.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.ekusa.ekusapp.MainActivity

class EkusaFirebaseMessagingService : FirebaseMessagingService() {
    override fun onRegistered(installationId: String) {
        getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(INSTALLATION_ID, installationId)
            .apply()
        super.onRegistered(installationId)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.data["title"] ?: message.notification?.title ?: "EKUSA update"
        val body = message.data["body"] ?: message.notification?.body ?: "You have a new notification."
        showNotification(message.data["notification_id"].orEmpty(), title, body)
    }

    private fun showNotification(notificationId: String, title: String, body: String) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "EKUSA notifications", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("notification_id", notificationId)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        manager.notify(notificationId.hashCode(), builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build())
    }

    companion object {
        const val PREFERENCES = "ekusa_push_installation"
        const val INSTALLATION_ID = "installation_id"
        private const val CHANNEL_ID = "ekusa_general"
    }
}
