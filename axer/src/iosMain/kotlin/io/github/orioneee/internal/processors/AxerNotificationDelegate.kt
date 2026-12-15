package io.github.orioneee.internal.processors

import io.github.orioneee.Axer
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

private class AxerNotificationDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit
    ) {
        withCompletionHandler(UNNotificationPresentationOptionList)
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit
    ) {
        if (didReceiveNotificationResponse.actionIdentifier == UNNotificationDefaultActionIdentifier) {
            Axer.openAxerUI()
        }
        withCompletionHandler()
    }
}

// Strong reference: UNUserNotificationCenter.delegate is weak.
private val axerNotificationDelegate = AxerNotificationDelegate()

/**
 * Installs Axer's delegate only when the host app has none, so the app's own
 * push handling (foreground presentation, taps, deep links) is never replaced.
 */
internal fun UNUserNotificationCenter.installAxerDelegateIfFree() {
    if (delegate == null) delegate = axerNotificationDelegate
}
