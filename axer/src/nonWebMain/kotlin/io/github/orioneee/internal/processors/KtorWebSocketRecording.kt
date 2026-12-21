package io.github.orioneee.internal.processors

import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.utils.io.InternalAPI
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.FrameType
import io.ktor.websocket.readReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ChannelIterator
import kotlinx.coroutines.channels.ChannelResult
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.SelectClause1

/**
 * The same session, with its frames recorded. Frames pass through untouched: incoming ones
 * are recorded as the app receives them, outgoing ones once they were accepted for sending.
 */
internal fun DefaultClientWebSocketSession.recordedBy(
    recorder: WebSocketRecorder,
): DefaultClientWebSocketSession =
    DefaultClientWebSocketSession(call, RecordingWebSocketSession(this, recorder))

@OptIn(InternalAPI::class)
private class RecordingWebSocketSession(
    private val delegate: DefaultWebSocketSession,
    private val recorder: WebSocketRecorder,
) : DefaultWebSocketSession by delegate {
    override val incoming: ReceiveChannel<Frame> = RecordingReceiveChannel(delegate.incoming, recorder)
    override val outgoing: SendChannel<Frame> = RecordingSendChannel(delegate.outgoing, recorder)

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        delegate.closeReason.invokeOnCompletion { cause ->
            safely {
                if (cause != null) {
                    recorder.onFailure(cause)
                } else {
                    val reason = delegate.closeReason.getCompleted()
                    recorder.onClosed(reason?.code?.toInt(), reason?.message)
                }
            }
        }
    }

    override suspend fun send(frame: Frame) {
        val message = recorder.captureOutgoing(frame)
        delegate.send(frame)
        message?.let { safely { recorder.record(it) } }
    }
}

private class RecordingSendChannel(
    private val delegate: SendChannel<Frame>,
    private val recorder: WebSocketRecorder,
) : SendChannel<Frame> by delegate {
    override suspend fun send(element: Frame) {
        val message = recorder.captureOutgoing(element)
        delegate.send(element)
        message?.let { safely { recorder.record(it) } }
    }

    override fun trySend(element: Frame): ChannelResult<Unit> {
        val message = recorder.captureOutgoing(element)
        return delegate.trySend(element).also { result ->
            if (result.isSuccess) message?.let { safely { recorder.record(it) } }
        }
    }
}

private class RecordingReceiveChannel(
    private val delegate: ReceiveChannel<Frame>,
    private val recorder: WebSocketRecorder,
) : ReceiveChannel<Frame> by delegate {
    private val selectRelay = lazy(::startSelectRelay)
    private val source: ReceiveChannel<Frame>
        get() = if (selectRelay.isInitialized()) selectRelay.value else delegate

    private fun received(frame: Frame, from: ReceiveChannel<Frame>): Frame {
        if (from === delegate) safely { recorder.captureIncoming(frame)?.let(recorder::record) }
        return frame
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun startSelectRelay(): Channel<Frame> {
        val relay = Channel<Frame>()
        GlobalScope.launch(Dispatchers.Unconfined) {
            while (true) {
                val result = delegate.receiveCatching()
                val frame = result.getOrNull()
                if (frame == null) {
                    relay.close(result.exceptionOrNull())
                    break
                }
                relay.send(received(frame, delegate))
            }
        }
        return relay
    }

    @DelicateCoroutinesApi
    override val isClosedForReceive: Boolean get() = source.isClosedForReceive

    @ExperimentalCoroutinesApi
    override val isEmpty: Boolean get() = source.isEmpty

    override val onReceive: SelectClause1<Frame> get() = selectRelay.value.onReceive

    override val onReceiveCatching: SelectClause1<ChannelResult<Frame>>
        get() = selectRelay.value.onReceiveCatching

    override suspend fun receive(): Frame = source.let { received(it.receive(), it) }

    override suspend fun receiveCatching(): ChannelResult<Frame> = source.let { from ->
        from.receiveCatching().also { result -> result.getOrNull()?.let { received(it, from) } }
    }

    override fun tryReceive(): ChannelResult<Frame> = source.let { from ->
        from.tryReceive().also { result -> result.getOrNull()?.let { received(it, from) } }
    }

    override fun cancel(cause: CancellationException?) {
        delegate.cancel(cause)
        if (selectRelay.isInitialized()) selectRelay.value.cancel(cause)
    }

    // for-loops, consumeEach and receiveAsFlow all read through the iterator.
    override fun iterator(): ChannelIterator<Frame> = object : ChannelIterator<Frame> {
        private var from = source
        private var iterator = from.iterator()
        private var hasFrame = false

        override suspend fun hasNext(): Boolean {
            if (!hasFrame && from !== source) {
                from = source
                iterator = from.iterator()
            }
            hasFrame = iterator.hasNext()
            return hasFrame
        }

        override fun next(): Frame {
            hasFrame = false
            return received(iterator.next(), from)
        }
    }
}

private fun WebSocketRecorder.captureOutgoing(frame: Frame): WebSocketEvent.Message? = try {
    when (frame.frameType) {
        FrameType.TEXT -> capture(isOutgoing = true, isBinary = false, frame.data)
        FrameType.BINARY -> capture(isOutgoing = true, isBinary = true, frame.data)
        FrameType.CLOSE -> {
            val reason = (frame as? Frame.Close)?.readReason()
            onCloseSent(reason?.code?.toInt(), reason?.message)
            null
        }

        else -> null
    }
} catch (_: Throwable) {
    null
}

private fun WebSocketRecorder.captureIncoming(frame: Frame): WebSocketEvent.Message? =
    when (frame.frameType) {
        FrameType.TEXT -> capture(isOutgoing = false, isBinary = false, frame.data)
        FrameType.BINARY -> capture(isOutgoing = false, isBinary = true, frame.data)
        else -> null
    }

private inline fun safely(block: () -> Unit) {
    try {
        block()
    } catch (e: Throwable) {
        println("Axer: failed to record a WebSocket frame: $e")
    }
}
