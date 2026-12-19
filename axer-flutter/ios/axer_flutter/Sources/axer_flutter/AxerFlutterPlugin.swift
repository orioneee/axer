import Flutter
#if AXER_ENABLED
import Axer
import AxerCore
#endif

/// Hands what Dart captured to Axer. Does nothing in profile and release builds, where Dart sends nothing.
public final class AxerFlutterPlugin: NSObject, FlutterPlugin {
    public static func register(with registrar: FlutterPluginRegistrar) {
        #if AXER_ENABLED
        // A serial queue: events stay in order, and large bodies are not decoded on the main thread.
        let channel = FlutterMethodChannel(
            name: "io.github.orioneee/axer",
            binaryMessenger: registrar.messenger(),
            codec: FlutterStandardMethodCodec.sharedInstance(),
            taskQueue: registrar.messenger().makeBackgroundTaskQueue?()
        )
        let handler = AxerHandler(channel)
        channel.setMethodCallHandler { call, result in handler.handle(call, result) }
        #endif
    }
}
