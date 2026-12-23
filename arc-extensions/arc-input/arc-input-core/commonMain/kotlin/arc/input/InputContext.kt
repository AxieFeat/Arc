package arc.input

import arc.window.Window
import arc.window.WindowEvent
import kotlin.jvm.JvmStatic

/**
 * Ordered input priority and a masked gameplay polling view. Physical polling is separate.
 */
class InputContext private constructor(private val window: Window, val priority: Int) : AutoCloseable {

    private val subscriptions = mutableListOf<AutoCloseable>()
    private var closed = false

    /**
     * Register a listener with this context's priority.
     *
     * @param listener Event callback returning true when it consumes an event.
     *
     * @return A subscription that can be closed independently.
     */
    fun subscribe(listener: (WindowEvent) -> Boolean): AutoCloseable {
        check(!closed)
        val subscription = window.events.subscribe(priority, listener)
        subscriptions += subscription
        return AutoCloseable { if (subscriptions.remove(subscription)) subscription.close() }
    }

    /**
     * Read the gameplay state after input masking.
     *
     * @param key Keyboard key or pointer button.
     *
     * @return True when the control is down and available to gameplay.
     */
    fun isPressed(key: KeyCode): Boolean = when (key.keyType) {
        KeyType.KEY -> window.events.gameplayKeyDown(key.id)
        KeyType.MOUSE -> window.events.gameplayButtonDown(key.id)
        else -> false
    }

    /**
     * Mask controls currently held at this priority.
     */
    fun maskHeldInput() {
        check(!closed)
        window.events.maskAll(priority)
    }

    override fun close() {
        if (closed) return
        closed = true
        subscriptions.asReversed().forEach { it.close() }
        subscriptions.clear()
    }

    companion object {

        /**
         * Attach an input context to a window.
         *
         * @param window Source of the ordered input stream.
         * @param priority Delivery priority of the listeners.
         *
         * @return A context owning its subscriptions.
         */
        @JvmStatic
        fun of(window: Window, priority: Int = 0) = InputContext(window, priority)
    }
}
