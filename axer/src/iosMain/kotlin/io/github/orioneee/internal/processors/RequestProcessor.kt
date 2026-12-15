package io.github.orioneee.internal.processors

import io.github.orioneee.internal.domain.requests.data.Transaction
import io.github.orioneee.internal.storage.AxerSettings
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter

private const val REQUESTS_NOTIFICATION_ID = "io.github.orioneee.axer.requests"

internal actual suspend fun updateNotification(requests: List<Transaction>) {
    if (!AxerSettings.enableRequestMonitor.get()) {
        return
    }
    val notificationText = requests.joinToString("\n") {
        val statusCode = it.responseStatus ?: "..."
        "${it.method} ${it.path} - $statusCode"
    }

    val content = UNMutableNotificationContent()
    content.setTitle("Axer")
    content.setBody(notificationText)

    // Stable identifier: each update replaces the previous requests notification.
    val request = UNNotificationRequest.requestWithIdentifier(
        REQUESTS_NOTIFICATION_ID,
        content,
        null
    )

    val center = UNUserNotificationCenter.currentNotificationCenter()
    center.installAxerDelegateIfFree()
    center.addNotificationRequest(request) { error ->
        if (error != null) {
            println("Axer: error adding notification: $error")
        }
    }
}
