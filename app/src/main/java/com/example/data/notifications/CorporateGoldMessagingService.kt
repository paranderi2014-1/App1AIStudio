package com.example.data.notifications

import android.util.Log
import com.example.data.remote.LegalFirestoreRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CorporateGoldMessagingService : FirebaseMessagingService() {

    private companion object {
        const val TAG = "CGMessagingService"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        NotificationHelper.saveLatestFcmTokenLocally(applicationContext, token)
        if (Firebase.auth.currentUser != null) {
            serviceScope.launch {
                try {
                    val repo = LegalFirestoreRepository(applicationContext)
                    val deviceId = NotificationHelper.getOrCreateInstallDeviceId(applicationContext)
                    repo.registerMessagingDevice(
                        deviceId = deviceId,
                        fcmToken = token,
                        appVersion = "1.0",
                        notificationsEnabled = NotificationHelper.hasNotificationPermission(applicationContext)
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to sync refreshed FCM token", e)
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val eventId = data["eventId"]
            ?: data["dedupKey"]
            ?: message.messageId
            ?: "msg_${System.currentTimeMillis()}"
        val category = LegalAlertCategory.safeFrom(data["category"].orEmpty())
        val title = message.notification?.title ?: data["title"] ?: "Corporate Gold · ${category.label}"
        val body = message.notification?.body ?: data["body"] ?: "Tienes un aviso jurídico pendiente."
        val resourceId = data["resourceId"].orEmpty()

        NotificationHelper.showLegalNotification(
            context = applicationContext,
            eventId = eventId,
            category = category,
            title = title,
            body = body,
            resourceId = resourceId
        )
    }
}
