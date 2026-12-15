package io.github.orioneee.internal.processors

import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.storage.AxerSettings
import platform.Foundation.NSUUID
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter

internal actual fun notifyAboutException(exception: AxerException) {
    val isEnabledRequests = AxerSettings.enableExceptionMonitor.get()
    if (!isEnabledRequests) {
        return
    }
    val content = UNMutableNotificationContent().apply {
        setTitle("Exception Captured")
        setBody("${exception.error.name}: ${exception.error.message}")
    }

    val uuid = NSUUID().UUIDString()

    val request = UNNotificationRequest.requestWithIdentifier(
        identifier = uuid,
        content = content,
        trigger = null // Immediate delivery
    )

    val center = UNUserNotificationCenter.currentNotificationCenter()
    center.installAxerDelegateIfFree()

    center.addNotificationRequest(request) { error ->
        // Optional: handle error
    }
}