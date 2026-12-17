package io.github.orioneee.internal

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Android 17 local network protection: an app targeting API 37 can't exchange traffic with
 * devices on the Wi-Fi without [PERMISSION], so the remote debugger can't reach Axer's server
 * (connections time out; adb forward still works, it goes through localhost).
 */
internal object LocalNetworkAccess {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    // Build.VERSION_CODES has no stable name for it yet.
    private const val ANDROID_17 = 37

    fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < ANDROID_17 ||
                // Older targets keep an implicit grant.
                context.applicationInfo.targetSdkVersion < ANDROID_17 ||
                context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
}
