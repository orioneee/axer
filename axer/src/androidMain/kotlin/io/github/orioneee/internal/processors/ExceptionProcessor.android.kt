package io.github.orioneee.internal.processors

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.orioneee.internal.NotificationInfo
import io.github.orioneee.axer.R
import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.storage.AxerSettings

internal actual fun notifyAboutException(exception: AxerException) {
    val isEnabledRequests = AxerSettings.enableExceptionMonitor.get()
    if (!isEnabledRequests) return

    val context: Context by IsolatedContext.koin.inject()
    val notificationManager = NotificationInfo.managerIfAllowed(context) ?: return

    val notificationText = exception.error.name
    val pendingIntent = PendingIntent.getActivity(
        context,
        0,
        NotificationInfo.getLaunchIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(context, NotificationInfo.CHANNEL_ID)
        .setContentTitle("Recorded new exception")
        .setContentText(notificationText)
        .setSmallIcon(R.drawable.bug_report)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

    // One slot, replaced by the latest exception: a crash loop must not exhaust the
    // per-app notification quota (exception.id is not assigned before insert anyway).
    notificationManager.notify(NotificationInfo.EXCEPTION_NOTIFICATION_ID, notification)
}
