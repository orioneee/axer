import 'recorder.dart';

/// There is no `dart:io` traffic on the web, and Axer doesn't run there.
void captureHttp(Recorder recorder) {}

T withoutHttpCapture<T>(T Function() action) => action();
