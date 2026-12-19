import 'dart:async';

/// [source] with callbacks that see its events first. The listener may replace its own handlers, pause
/// and cancel as usual.
Stream<T> tap<T>(
  Stream<T> source, {
  void Function(T data)? onData,
  void Function(Object error, StackTrace stackTrace)? onError,
  void Function()? onDone,
  void Function()? onCancel,
}) {
  final tapped = source.transform(
    StreamTransformer<T, T>.fromHandlers(
      handleData: (data, sink) {
        onData?.call(data);
        sink.add(data);
      },
      handleError: (error, stackTrace, sink) {
        onError?.call(error, stackTrace);
        sink.addError(error, stackTrace);
      },
      handleDone: (sink) {
        onDone?.call();
        sink.close();
      },
    ),
  );
  return onCancel == null ? tapped : _CancelTap(tapped, onCancel);
}

final class _CancelTap<T> extends Stream<T> {
  _CancelTap(this._source, this._onCancel);

  final Stream<T> _source;
  final void Function() _onCancel;

  @override
  bool get isBroadcast => _source.isBroadcast;

  @override
  StreamSubscription<T> listen(
    void Function(T event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => _CancelTapSubscription(
    _source.listen(onData, onError: onError, onDone: onDone, cancelOnError: cancelOnError),
    _onCancel,
  );
}

final class _CancelTapSubscription<T> implements StreamSubscription<T> {
  _CancelTapSubscription(this._inner, this._onCancel);

  final StreamSubscription<T> _inner;
  final void Function() _onCancel;

  @override
  Future<void> cancel() {
    _onCancel();
    return _inner.cancel();
  }

  @override
  void onData(void Function(T data)? handleData) => _inner.onData(handleData);
  @override
  void onError(Function? handleError) => _inner.onError(handleError);
  @override
  void onDone(void Function()? handleDone) => _inner.onDone(handleDone);
  @override
  void pause([Future<void>? resumeSignal]) => _inner.pause(resumeSignal);
  @override
  void resume() => _inner.resume();
  @override
  bool get isPaused => _inner.isPaused;
  @override
  Future<E> asFuture<E>([E? futureValue]) => _inner.asFuture(futureValue);
}
