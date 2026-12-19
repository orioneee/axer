package io.github.orioneee.internal.room

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize

@OptIn(ExperimentalForeignApi::class)
internal actual fun fileStamp(path: String): Any? {
    val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, error = null)
    return listOf(attributes?.get(NSFileModificationDate), attributes?.get(NSFileSize))
}
