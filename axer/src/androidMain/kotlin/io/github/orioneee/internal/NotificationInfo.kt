package io.github.orioneee.internal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import android.content.Intent
import io.github.orioneee.AxerActivity

internal object NotificationInfo {
    @Volatile
    private var channelCreated = false

    /** Creates the channel once per process (API 26+). */
    fun ensureChannel(manager: NotificationManager) {
        if (channelCreated || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW)
        )
        channelCreated = true
    }

    /**
     * Manager ready to post, or null when the user disabled notifications for the app
     * or (API 33+) did not grant POST_NOTIFICATIONS: posting would only be dropped.
     */
    fun managerIfAllowed(context: Context): NotificationManager? {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return null
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(manager)
        return manager
    }

    const val REQUEST_NOTIFICATION_ID = 0x41584501
    const val EXCEPTION_NOTIFICATION_ID = 0x41584502
    const val CHANNEL_ID = "axer_notification_channel"
    const val CHANNEL_NAME = "Axer Notification Channel"
    const val SHORTCUT_ID = "axer_shortcut"
    const val SERVER_SERVICE_NOTIFICATION_ID = 0x41584503

    fun getLaunchIntent(context: Context): Intent {
        return Intent(context, AxerActivity::class.java).apply {
            setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        }
    }
}