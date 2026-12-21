package io.github.orioneee.internal.utils

import kotlinx.coroutines.flow.Flow
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.writeString
import io.github.orioneee.internal.domain.logs.LogLine
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.serialization.json.Json
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataUsingEncoding
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIActivityViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal actual object DataExporter {

    actual fun exportLogs(logs: List<LogLine>) {
        val textContent = logs.joinToString("\n") { it.toString() }
        exportText(textContent, "logs_${NSDate().timeIntervalSince1970.toLong()}.txt")
    }

    actual fun exportText(text: String, filename: String) = share(text, filename)

    actual fun exportHar(har: HarFile) {
        val text = try {
            HarJson.encodeToString(HarFile.serializer(), har)
        } catch (e: Exception) {
            println("Failed to encode HAR: $e")
            return
        }
        share(text, "har_${NSDate().timeIntervalSince1970.toLong()}.har")
    }

    actual suspend fun exportHarStreaming(requests: Flow<HarSource>) {
        val path = NSTemporaryDirectory() + "har_${NSDate().timeIntervalSince1970.toLong()}.har"
        SystemFileSystem.sink(Path(path)).buffered().use { sink ->
            streamHarJson(requests) { sink.writeString(it) }
        }
        share(path)
    }

    /** Writes [text] to a temporary file and opens the share sheet with it. */
    private fun share(text: String, fileName: String) {
        val path = NSTemporaryDirectory() + fileName
        val data = (text as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        NSFileManager.defaultManager.createFileAtPath(path, data, attributes = null)
        share(path)
    }

    private fun share(path: String) {
        if (NSThread.isMainThread) presentShareSheet(path) else dispatch_async(dispatch_get_main_queue()) { presentShareSheet(path) }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun presentShareSheet(path: String) {
        val top = topViewController() ?: return
        val sheet = UIActivityViewController(
            activityItems = listOf(NSURL.fileURLWithPath(path)),
            applicationActivities = null,
        )
        // On iPad the sheet is a popover, and UIKit throws when one has nothing to point at.
        sheet.popoverPresentationController?.apply {
            sourceView = top.view
            sourceRect = top.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
            permittedArrowDirections = 0uL
        }
        top.presentViewController(sheet, animated = true, completion = null)
    }
}
