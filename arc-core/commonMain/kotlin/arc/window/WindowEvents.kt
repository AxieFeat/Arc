package arc.window

import kotlinx.coroutines.channels.Channel

/**
 * Ordered render-thread transport. One window owns native callbacks; listeners never install callbacks.
 */
@Suppress("TooManyFunctions") // Dispatch and masking share a single ordered event stream.
class WindowEvents : AutoCloseable {

    private class CloseHandler(val callback: () -> Unit)

    private val queue = Channel<WindowEvent>(Channel.UNLIMITED)
    private val listeners = WindowListeners()
    private val closing = mutableListOf<CloseHandler>()
    private val input = WindowInputState()
    private var sequence = 0L
    private var deferred = 0
    private var draining = false
    private var closed = false

    /**
     * Number of active input subscriptions.
     */
    val listenerCount get() = listeners.size

    /**
     * Focus at the last delivered event, including while a UI lease defers newer events.
     */
    val focused get() = input.focused

    /**
     * Changes whenever the next cursor position must start a new sequence of deltas.
     */
    var pointerGeneration = 0L
        internal set

    /**
     * Detaches a window-owned input service before native resources are released.
     *
     * @param callback Handler invoked when the event occurs.
     *
     * @return Subscription that unregisters the close handler when closed.
     */
    fun onClose(callback: () -> Unit): AutoCloseable {
        check(!closed)
        val handler = CloseHandler(callback)
        closing.add(handler)
        return AutoCloseable { closing.remove(handler) }
    }

    /**
     * Reserves the next sequence number for an event from this window.
     */
    fun nextSequence() = ++sequence

    /**
     * Queues an event for the next ordered drain.
     *
     * @param event Event to queue for delivery.
     */
    fun enqueue(event: WindowEvent) {
        check(!closed)
        queue.trySend(event).getOrThrow()
    }

    /**
     * Registers a listener; higher priorities run first and true consumes the event.
     *
     * @param priority Delivery priority of the input handler.
     * @param listener Handler returning true to consume an event.
     *
     * @return Subscription that removes the listener when closed.
     */
    fun subscribe(priority: Int = 0, listener: (WindowEvent) -> Boolean): AutoCloseable {
        check(!closed)
        return listeners.subscribe(priority, listener)
    }

    /**
     * A UI lease defers delivery until its frame has current metrics/layout.
     *
     * @return Scope that ends this deferral when closed.
     */
    fun deferAutomaticDelivery(): AutoCloseable {
        check(!closed)
        deferred++
        var active = true

        return AutoCloseable {
            if (active) {
                active = false
                deferred--
            }
        }
    }

    /**
     * Drains queued events unless a frame-delivery lease is active.
     */
    fun drainAutomatically() {
        if (deferred == 0) drain()
    }

    /**
     * Delivers queued events in order; recursive delivery is rejected.
     */
    fun drain() {
        check(!closed && !draining) { "Window input cannot be closed or recursively drained" }
        draining = true

        try {
            while (true) {
                val event = queue.tryReceive().getOrNull() ?: break

                // Keep the release boundary for this delivery, but retire its gesture before user code can throw.
                val boundary = input.boundary(event)
                input.beforeDelivery(event)
                if (event is FocusEvent || event is PointerBoundary) resetPointer()

                // A consumed press also suppresses repeats/releases below its consuming priority,
                // even if that listener/menu has since closed. Higher input layers still receive cleanup.
                val consumer = listeners.deliver(event, boundary)
                if (closed) return
                if (event is PointerMotion && (consumer != null || boundary != null)) resetPointer()
                if (consumer != null) input.consumed(event, consumer)
            }
        } finally {
            draining = false
        }
    }

    /**
     * Reports a held key only when its gesture is available to gameplay.
     *
     * @param physicalCode Physical key identifier reported by the backend.
     */
    fun gameplayKeyDown(physicalCode: Int) = input.gameplayKeyDown(physicalCode)

    /**
     * Reports a held pointer button only when its gesture is available to gameplay.
     *
     * @param button Pointer button to test.
     */
    fun gameplayButtonDown(button: Int) = input.gameplayButtonDown(button)

    /**
     * Test one active contact after UI consumption.
     *
     * @param id Identifier of the active pointer contact.
     */
    fun gameplayContactDown(id: Long) = input.gameplayContactDown(id)

    /**
     * Masks currently held gestures until release without synthesizing input events.
     *
     * @param priority Priority at which lower-priority consumers are masked.
     */
    fun maskAll(priority: Int = 0) {
        resetPointer()
        input.maskAll(priority)
    }

    override fun close() {
        if (closed) return

        closed = true
        queue.cancel()
        listeners.clear()
        input.clear()

        // A failing owner must not keep the remaining services attached to a closed window.
        var failure: Throwable? = null
        while (closing.isNotEmpty()) {
            val error = runCatching { closing.removeLast().callback() }.exceptionOrNull() ?: continue
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
        failure?.let { throw it }
    }
}

/**
 * Discard pending movement on a cursor capture change or a host cursor warp.
 */
fun WindowEvents.resetPointer() {
    pointerGeneration++
}
