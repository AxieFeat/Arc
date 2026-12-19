package arc.window

import kotlinx.coroutines.channels.Channel

/**
 * Ordered render-thread transport. One window owns native callbacks; listeners never install callbacks.
 */
@Suppress("TooManyFunctions")
class WindowEvents : AutoCloseable {

    private val queue = Channel<WindowEvent>(Channel.UNLIMITED)
    private val listeners = WindowListeners()
    private val closing = mutableListOf<() -> Unit>()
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
     */
    fun onClose(callback: () -> Unit): AutoCloseable {
        check(!closed)
        closing.add(callback)
        return AutoCloseable { closing.remove(callback) }
    }

    /**
     * Reserves the next sequence number for an event from this window.
     */
    fun nextSequence() = ++sequence

    /**
     * Queues an event for the next ordered drain.
     */
    fun enqueue(event: WindowEvent) {
        check(!closed)
        queue.trySend(event).getOrThrow()
    }

    /**
     * Registers a listener; higher priorities run first and true consumes the event.
     */
    fun subscribe(priority: Int = 0, listener: (WindowEvent) -> Boolean): AutoCloseable {
        check(!closed)
        return listeners.subscribe(priority, listener)
    }

    /**
     * A UI lease defers delivery until its frame has current metrics/layout.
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

                input.beforeDelivery(event)
                if (event is FocusEvent || event is PointerBoundary) resetPointer()

                // A consumed press also suppresses repeats/releases below its consuming priority,
                // even if that listener/menu has since closed. Higher input layers still receive cleanup.
                val boundary = input.boundary(event)
                val consumer = listeners.deliver(event, boundary)
                if (closed) return
                if (event is PointerMotion && (consumer != null || boundary != null)) resetPointer()
                input.afterDelivery(event, boundary, consumer)
            }
        } finally {
            draining = false
        }
    }

    /**
     * Reports a held key only when its gesture is available to gameplay.
     */
    fun gameplayKeyDown(physicalCode: Int) = input.gameplayKeyDown(physicalCode)

    /**
     * Reports a held pointer button only when its gesture is available to gameplay.
     */
    fun gameplayButtonDown(button: Int) = input.gameplayButtonDown(button)

    /** Test one active contact after UI consumption. */
    fun gameplayContactDown(id: Long) = input.gameplayContactDown(id)

    /**
     * Masks currently held gestures until release without synthesizing input events.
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
            val error = runCatching { closing.removeLast().invoke() }.exceptionOrNull() ?: continue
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
