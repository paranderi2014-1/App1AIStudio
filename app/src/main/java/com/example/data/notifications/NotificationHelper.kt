package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.remote.LegalFirestoreRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import java.util.UUID

object NotificationHelper {

    private const val TAG = "CorporateGoldNotify"
    const val CHANNEL_DEADLINES_ID = "cg_deadlines_high"
    const val CHANNEL_TASKS_ID = "cg_tasks_alerts"
    const val EXTRA_TARGET_TAB = "extra_target_tab"
    const val EXTRA_RESOURCE_ID = "extra_resource_id"

    private const val PREFS_NAME = "corporate_gold_notifications_prefs"
    private const val KEY_DEVICE_ID = "install_device_id"
    private const val KEY_FCM_TOKEN = "last_fcm_token"
    private const val KEY_DEDUP_EVENTS = "dedup_event_ids"
    private const val MAX_DEDUP_ENTRIES = 160

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val deadlinesChannel = NotificationChannel(
            CHANNEL_DEADLINES_ID,
            "Vencimientos Procesales y Audiencias",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alertas críticas de plazos CPC/COJ, audiencias y cargos de gracia."
            enableVibration(true)
        }

        val tasksChannel = NotificationChannel(
            CHANNEL_TASKS_ID,
            "Tareas Jurídicas y Alertas",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Recordatorios de tareas de estudio, expedientes y avisos administrativos."
        }

        manager.createNotificationChannel(deadlinesChannel)
        manager.createNotificationChannel(tasksChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun getOrCreateInstallDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "and_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun saveLatestFcmTokenLocally(context: Context, token: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
    }

    fun getCachedFcmToken(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_FCM_TOKEN, null)

    @Synchronized
    fun shouldDisplayAndRecordEvent(context: Context, eventId: String): Boolean {
        val clean = eventId.trim()
        if (clean.isEmpty()) return true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getString(KEY_DEDUP_EVENTS, "").orEmpty()
            .split("|")
            .filter { it.isNotBlank() }
        if (clean in current) {
            Log.d(TAG, "Duplicate notification suppressed: $clean")
            return false
        }
        val updated = (current + clean).takeLast(MAX_DEDUP_ENTRIES)
        prefs.edit().putString(KEY_DEDUP_EVENTS, updated.joinToString("|")).apply()
        return true
    }

    fun showLegalNotification(
        context: Context,
        eventId: String,
        category: LegalAlertCategory,
        title: String,
        body: String,
        resourceId: String = ""
    ): Boolean {
        ensureChannels(context)
        if (!shouldDisplayAndRecordEvent(context, eventId)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; skipping system notification display.")
            return false
        }

        val channelId = if (category == LegalAlertCategory.VENCIMIENTO || category == LegalAlertCategory.AUDIENCIA) {
            CHANNEL_DEADLINES_ID
        } else {
            CHANNEL_TASKS_ID
        }
        val priority = if (channelId == CHANNEL_DEADLINES_ID) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, "OPERATIONS")
            putExtra(EXTRA_RESOURCE_ID, resourceId)
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(
            context,
            eventId.hashCode(),
            launchIntent,
            pendingFlags
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_scale)
            .setContentTitle(title.ifBlank { "Corporate Gold · ${category.label}" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(eventId.hashCode(), notification)
        return true
    }

    suspend fun syncDeviceTokenWithFirestore(
        context: Context,
        firestoreRepo: LegalFirestoreRepository
    ): Result<String> {
        return try {
            if (Firebase.auth.currentUser == null) {
                return Result.failure(IllegalStateException("Inicia sesión antes de registrar el dispositivo."))
            }
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isBlank()) {
                return Result.failure(IllegalStateException("FCM no devolvió un token válido."))
            }
            saveLatestFcmTokenLocally(context, token)
            val deviceId = getOrCreateInstallDeviceId(context)
            val appVersion = try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
            } catch (_: Exception) {
                "1.0"
            }
            val res = firestoreRepo.registerMessagingDevice(
                deviceId = deviceId,
                fcmToken = token,
                appVersion = appVersion,
                notificationsEnabled = hasNotificationPermission(context)
            )
            if (res.isSuccess) Result.success(token) else Result.failure(res.exceptionOrNull() ?: IllegalStateException("Error al guardar token"))
        } catch (e: Exception) {
            Log.e(TAG, "FCM token registration failed", e)
            Result.failure(e)
        }
    }
}
