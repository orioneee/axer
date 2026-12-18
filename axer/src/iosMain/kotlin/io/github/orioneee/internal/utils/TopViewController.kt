package io.github.orioneee.internal.utils

import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/** The controller on top of everything the app shows, which is the only one that can present another. */
internal fun topViewController(): UIViewController? {
    var top = activeWindow()?.rootViewController ?: return null
    while (true) {
        top = top.presentedViewController?.takeUnless { it.isBeingDismissed() } ?: return top
    }
}

private fun activeWindow(): UIWindow? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        .sortedByDescending { it.activationState == UISceneActivationStateForegroundActive }
    val windows = scenes.flatMap { it.windows.filterIsInstance<UIWindow>() }
    return windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull { it.rootViewController != null }
}
