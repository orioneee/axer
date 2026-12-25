package io.github.orioneee.internal.capture

import android.os.Handler
import android.os.Looper

internal actual fun afterAppStart(block: () -> Unit) {
    Handler(Looper.getMainLooper()).post(block)
}
