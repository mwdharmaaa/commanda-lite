package com.commanda.lite.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.commanda.lite.R
import com.commanda.lite.ui.TerminalActivity

/**
 * Builds the persistent Foreground Service notification with WakeLock and Exit actions.
 */
object SessionNotificationFactory {

    const val CHANNEL_ID = "commanda_session_channel"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        profileId: String,
        isRunning: Boolean,
        wakeLockActive: Boolean
    ): Notification {
        ensureChannel(context)

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, TerminalActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeActionIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, CommandaSessionService::class.java).apply {
                action = CommandaSessionService.ACTION_TOGGLE_WAKELOCK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exitActionIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, CommandaSessionService::class.java).apply {
                action = CommandaSessionService.ACTION_EXIT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stateLabel = if (isRunning) "active" else "stopped"
        val wakeLabel = if (wakeLockActive) {
            context.getString(R.string.action_wakelock_off)
        } else {
            context.getString(R.string.action_wakelock_on)
        }
        val wakeStatus = if (wakeLockActive) "WakeLock On" else "WakeLock Off"

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_terminal)
            .setContentTitle("Commanda Lite - $profileId ($stateLabel)")
            .setContentText("Single-session terminal | $wakeStatus")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, wakeLabel, wakeActionIntent)
            .addAction(0, context.getString(R.string.action_exit), exitActionIntent)
            .build()
    }
}
