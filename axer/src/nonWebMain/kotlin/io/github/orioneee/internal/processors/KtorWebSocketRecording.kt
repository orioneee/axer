package io.github.orioneee.internal.processors

import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.utils.io.InternalAPI
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.FrameType
import io.ktor.websocket.readReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ChannelIterator
import kotlinx.coroutines.channels.ChannelResult
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel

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
    private fun received(frame: Frame): Frame {
        safely { recorder.captureIncoming(frame)?.let(recorder::record) }
        return frame
    }

    override suspend fun receive(): Frame = received(delegate.receive())

    override suspend fun receiveCatching(): ChannelResult<Frame> =
        delegate.receiveCatching().also { result -> result.getOrNull()?.let(::received) }

    override fun tryReceive(): ChannelResult<Frame> =
        delegate.tryReceive().also { result -> result.getOrNull()?.let(::received) }

    // for-loops, consumeEach and receiveAsFlow all read through the iterator.
    override fun iterator(): ChannelIterator<Frame> {
        val iterator = delegate.iterator()
        return object : ChannelIterator<Frame> {
            override suspend fun hasNext(): Boolean = iterator.hasNext()
            override fun next(): Frame = received(iterator.next())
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
