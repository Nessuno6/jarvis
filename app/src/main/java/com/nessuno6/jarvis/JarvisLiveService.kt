package com.nessuno6.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Live Notification / Samsung One UI Now Bar service for Jarvis.
 *
 * Dual-path promotion (identical to NowBrief):
 * - Samsung One UI 7–9: injects a sleek warm-orange pill directly into the Samsung Now Bar
 *   using `semFlags | 32768` + `android.ongoingActivityNoti.*` extras on a quiet channel.
 * - Android 16/17 Native Live Update: promotes a live status chip via
 *   `setRequestPromotedOngoing(true)` + `setShortCriticalText()` + `POST_PROMOTED_NOTIFICATIONS`.
 *
 * Strictly privacy-safe: never displays private chat contents on the lock screen or Now Bar.
 */
class JarvisLiveService : Service() {

    private val isSamsung: Boolean
        get() = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val status = intent?.getStringExtra(EXTRA_STATUS).orEmpty().ifBlank { "Ready" }
        val detail = intent?.getStringExtra(EXTRA_DETAIL).orEmpty().ifBlank { "Tap to ask Jarvis" }
        val chip = intent?.getStringExtra(EXTRA_CHIP).orEmpty().ifBlank { "Jarvis" }

        val notification = buildNotification(status, detail, chip)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun ensureChannels() {
        val samsungChannel = NotificationChannel(
            SAMSUNG_CHANNEL_ID,
            "Jarvis Now Bar",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Keeps Jarvis live in the Samsung One UI Now Bar"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        val liveChannel = NotificationChannel(
            LIVE_CHANNEL_ID,
            "Jarvis Live Update",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Live status pill for Jarvis"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(samsungChannel)
        notificationManager.createNotificationChannel(liveChannel)
    }

    private fun buildNotification(status: String, detail: String, chip: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_VOICE_ASK
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            901,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return if (isSamsung) {
            buildSamsungNowBarNotification(status, detail, chip, pendingIntent)
        } else {
            buildAndroidLiveUpdateNotification(status, detail, chip, pendingIntent)
        }
    }

    private fun buildSamsungNowBarNotification(
        status: String,
        detail: String,
        chip: String,
        pendingIntent: PendingIntent,
    ): Notification {
        val extras = Bundle().apply {
            putInt("android.ongoingActivityNoti.style", 1)
            putString("android.ongoingActivityNoti.primaryInfo", "Jarvis · $status")
            putString("android.ongoingActivityNoti.secondaryInfo", detail)
            putString("android.ongoingActivityNoti.nowbarPrimaryInfo", "Jarvis")
            putString("android.ongoingActivityNoti.nowbarSecondaryInfo", status)
            putString("android.ongoingActivityNoti.chipExpandedText", chip)
            // Warm Iron Man J.A.R.V.I.S. orange Now Bar pill background
            putInt("android.ongoingActivityNoti.chipBgColor", 0xFFE85A14.toInt())
        }

        val notif = NotificationCompat.Builder(this, SAMSUNG_CHANNEL_ID)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSmallIcon(R.drawable.ic_jarvis_nowbar)
            .setContentTitle("Jarvis · $status")
            .setContentText(detail)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addExtras(extras)
            .build()

        // Samsung One UI Now Bar ongoing activity flag (semFlags bit 32768)
        runCatching {
            val field = Notification::class.java.getDeclaredField("semFlags")
            field.isAccessible = true
            field.setInt(notif, field.getInt(notif) or 32768)
        }
        return notif
    }

    private fun buildAndroidLiveUpdateNotification(
        status: String,
        detail: String,
        chip: String,
        pendingIntent: PendingIntent,
    ): Notification {
        val builder = NotificationCompat.Builder(this, LIVE_CHANNEL_ID)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setSmallIcon(R.drawable.ic_jarvis_nowbar)
            .setContentTitle("Jarvis · $status")
            .setContentText(detail)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(detail)
                    .setBigContentTitle("Jarvis · $status"),
            )

        // Android 16+ Native Live Update promotion (safe reflection fallback if older compat)
        runCatching {
            builder.setShortCriticalText(chip.take(7))
            builder.setRequestPromotedOngoing(true)
        }
        return builder.build()
    }

    companion object {
        private const val SAMSUNG_CHANNEL_ID = "jarvis_nowbar_samsung"
        private const val LIVE_CHANNEL_ID = "jarvis_live_update"
        private const val NOTIFICATION_ID = 7041

        const val ACTION_UPDATE = "com.nessuno6.jarvis.LIVE_UPDATE"
        const val ACTION_STOP = "com.nessuno6.jarvis.LIVE_STOP"
        const val EXTRA_STATUS = "status"
        const val EXTRA_DETAIL = "detail"
        const val EXTRA_CHIP = "chip"

        fun update(context: Context, status: String, detail: String, chip: String = "Jarvis") {
            runCatching {
                val intent = Intent(context, JarvisLiveService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_STATUS, status)
                    putExtra(EXTRA_DETAIL, detail)
                    putExtra(EXTRA_CHIP, chip)
                }
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, JarvisLiveService::class.java))
            }
        }
    }
}
