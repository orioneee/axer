package io.github.orioneee.internal

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.orioneee.internal.storage.AxerSettings

/** Runtime permissions Axer uses. [AxerActivity][io.github.orioneee.AxerActivity] asks for them when it opens. */
internal object AxerPermissions {
    private const val NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"

    /**
     * Android 17 local network protection: an app targeting API 37 can't exchange traffic with
     * devices on the Wi-Fi without it, so the remote debugger can't reach Axer's server
     * (connections time out; adb forward still works, it goes through localhost).
     */
    private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

    // Build.VERSION_CODES has no stable name for it yet.
    private const val ANDROID_17 = 37

    /** Permissions that this device and target SDK require and the user has not granted. */
    fun missing(context: Context): List<String> = listOfNotNull(
        (NOTIFICATIONS to Build.VERSION_CODES.TIRAMISU).takeIf { AxerSettings.isSendNotification.get() },
        LOCAL_NETWORK to ANDROID_17,
    ).filter { (permission, since) ->
        Build.VERSION.SDK_INT >= since &&
                // Apps with an older target can't ask: the system handles these itself.
                context.applicationInfo.targetSdkVersion >= since &&
                context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
    }.map { (permission, _) -> permission }
}
