package arc.input

import arc.input.gamepad.Gamepads
import arc.input.keyboard.KeyboardInput
import arc.input.mouse.MouseInput
import arc.window.KeyboardEvent
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.PointerWheel
import arc.window.Window
import arc.window.WindowEvent
import arc.window.WindowEvents

/**
 * Gameplay input for one event stream. Hook and drain on the window owner's thread.
 * Bindings run synchronously unless a legacy dispatcher is supplied. Removing a binding or
 * unhooking a stream cancels its callbacks that have not yet started.
 */
class WindowInputEngine(
    dispatch: ((() -> Unit) -> Unit)? = null
) : InputEngine, InputEngine.Provider, AutoCloseable {

    private var window: Window? = null
    private var events: WindowEvents? = null
    private var subscription: AutoCloseable? = null
    private var closing: AutoCloseable? = null
    private var controllers: Gamepads.Session? = null
    private var controllerSource: Gamepads.Source? = null

    private val keys = WindowBindings(KeyCode.ANY_KEY, this, dispatch)
    private val buttons = WindowBindings(KeyCode.ANY_MOUSE, this, dispatch)
    private val pointer = WindowMouse({ events }, buttons)

    override val gamepads: Gamepads
        get() {
            controllers?.let { return it }
            val source = controllerSource ?: (window?.backend as? Gamepads.Source) ?: return Gamepads.NONE
            return source.openGamepads().also { controllers = it }
        }

    override val mouse: MouseInput get() = pointer

    override val keyboard: KeyboardInput = object : KeyboardInput {

        override val bindingProcessor: BindingProcessor = keys

        override fun isPressed(key: KeyCode): Boolean {
            return key.keyType == KeyType.KEY && events?.gameplayKeyDown(key.id) == true
        }

        override fun isReleased(key: KeyCode) = key.keyType == KeyType.KEY && !isPressed(key)
    }

    override val physicalKeyboard: KeyboardInput = object : KeyboardInput by keyboard {

        override fun isPressed(key: KeyCode) = key.keyType == KeyType.KEY && window?.isPhysicallyPressed(key) == true
        override fun isReleased(key: KeyCode) = key.keyType == KeyType.KEY && !isPressed(key)
    }

    override val physicalMouse: MouseInput = object : MouseInput by pointer {

        override fun isPressed(key: KeyCode) = key.keyType == KeyType.MOUSE && window?.isPhysicallyPressed(key) == true
        override fun isReleased(key: KeyCode) = key.keyType == KeyType.MOUSE && !isPressed(key)
    }

    override fun provide(): InputEngine = this

    fun hook(window: Window) {
        hook(window.events)
        this.window = window
    }

    /**
     * Event-only hosts can omit physical polling entirely.
     *
     * @param events Event stream of the active window.
     */
    fun hook(events: WindowEvents) {
        unhook()
        subscription = events.subscribe(GAMEPLAY_PRIORITY, ::onEvent)
        closing = events.onClose(::unhook)
        this.events = events
    }

    /**
     * Hook an event-only transport with an independent, lazily opened controller source.
     * Unhooking or closing the transport releases the session, not the source itself.
     *
     * @param events Ordered window events used for keyboard and mouse input.
     * @param source Optional host integration for physical gamepads.
     */
    fun hook(events: WindowEvents, source: Gamepads.Source) {
        hook(events)
        controllerSource = source
    }

    fun unhook() {
        keys.detach()
        buttons.detach()
        subscription?.close()
        subscription = null
        closing?.close()
        closing = null
        events = null
        window = null
        pointer.clear()
        controllerSource = null
        val session = controllers
        controllers = null
        session?.close()
    }

    private fun onEvent(event: WindowEvent): Boolean {
        if (events?.focused != true) return false

        when (event) {
            is KeyboardEvent -> keys.update(event.physicalCode, event.action)
            is PointerButton -> buttons.update(event.button, event.action)
            is PointerMotion -> pointer.move(event)
            is PointerWheel -> buttons.scroll(event)
        }
        return false
    }

    override fun close() = unhook()

    companion object {

        private const val GAMEPLAY_PRIORITY = -100
    }
}
