package io.github.orioneee.internal.presentation

import androidx.compose.ui.window.ComposeUIViewController
import io.github.orioneee.AxerUIEntryPoint
import platform.UIKit.UIViewController

/** Axer's whole UI as a view controller. */
fun axerViewController(): UIViewController = ComposeUIViewController(
    // A debug tool must not crash the app over CADisableMinimumFrameDurationOnPhone in its Info.plist.
    configure = { enforceStrictPlistSanityCheck = false },
) {
    AxerUIEntryPoint().Screen()
}
