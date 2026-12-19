package io.github.orioneee.axer_flutter;

import androidx.annotation.NonNull;

import io.flutter.embedding.engine.plugins.FlutterPlugin;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.MethodChannel;
import io.flutter.plugin.common.StandardMethodCodec;

/** Connects Dart to AxerHandler, which exists only in debug builds. In the others this does nothing. */
public final class AxerFlutterPlugin implements FlutterPlugin {
    private MethodChannel channel;

    @Override
    public void onAttachedToEngine(@NonNull FlutterPluginBinding binding) {
        BinaryMessenger messenger = binding.getBinaryMessenger();
        // A serial queue: events stay in order, and large bodies are not decoded on the main thread.
        channel = new MethodChannel(
                messenger, "io.github.orioneee/axer", StandardMethodCodec.INSTANCE, messenger.makeBackgroundTaskQueue());
        try {
            channel.setMethodCallHandler((MethodChannel.MethodCallHandler)
                    Class.forName("io.github.orioneee.axer_flutter.AxerHandler")
                            .getConstructor(MethodChannel.class)
                            .newInstance(channel));
        } catch (ClassNotFoundException e) {
            channel = null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Axer can't start", e);
        }
    }

    @Override
    public void onDetachedFromEngine(@NonNull FlutterPluginBinding binding) {
        if (channel != null) channel.setMethodCallHandler(null);
        channel = null;
    }
}
