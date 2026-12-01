package com.example.aimentor.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.aimentor.MainActivity
import com.example.aimentor.R
import com.example.aimentor.repositories.StudyRepository

/**
 * Service dispatching Android OS notifications and scheduling study reminders.
 */
class NotificationHelper(private val context: Context) {

    private val appContext = context.applicationContext
    private val studyRepository = StudyRepository(appContext)
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val CHANNEL_ID = "ai_study_mentor_channel"
        private const val CHANNEL_NAME = "AI Study Mentor Reminders"
    }

    init {
        createNotificationChannelIfNeeded()
    }

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Study reminders, mistake alerts, and weekly learning summaries"
            }
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    // Pushes notification to Android OS tray with deep-link PendingIntent
    @SuppressLint("MissingPermission")
    fun sendNotification(
        userId: Int,
        title: String,
        message: String,
        type: String = "Reminder",
        targetTab: Int = 1
    ): Boolean {
        // Luu vao SQLite notifications table
        if (userId != -1) {
            studyRepository.addNotification(userId, message, type)
        }

        if (!hasNotificationPermission()) {
            return false
        }

        return try {
            val deepLinkIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("OPEN_TAB", targetTab)
            }
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                (System.currentTimeMillis() % 10000).toInt(),
                deepLinkIntent,
                pendingFlags
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.quiz_24dp)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(appContext)
                .notify((System.currentTimeMillis() % 100000).toInt(), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    // Phuong thuc scheduleReminder() theo Table 28
    fun scheduleReminder(
        userId: Int,
        delaySeconds: Long,
        title: String,
        message: String,
        type: String = "Reminder",
        targetTab: Int = 1,
        onDispatched: (() -> Unit)? = null
    ) {
        handler.postDelayed({
            sendNotification(userId, title, message, type, targetTab)
            onDispatched?.invoke()
        }, delaySeconds * 1000L)
    }
}
