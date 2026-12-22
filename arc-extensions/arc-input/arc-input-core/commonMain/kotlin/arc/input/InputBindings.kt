package arc.input

import arc.input.mouse.MouseBinding

/**
 * Named bindings owned by one feature. Create a scope with [InputEngine.bindings].
 * Configure and close it on the input owner's thread.
 */
class InputBindings internal constructor(private val engine: InputEngine) : AutoCloseable {

    private val registrations = mutableListOf<Registration>()
    private var closed = false

    /**
     * Run [action] on a gameplay key or button press, excluding repeats.
     * [KeyCode.ANY], [KeyCode.ANY_KEY] and [KeyCode.ANY_MOUSE] accept any matching control.
     *
     * @param id Unique registration name on the selected input device(s).
     * @param key Control or wildcard to observe.
     * @param action Receives the actual physical control.
     */
    fun onPress(id: String, key: KeyCode, action: (KeyCode) -> Unit) {
        registerKey(KeyBinding(id, key, pressed = action))
    }

    /**
     * Run [action] on a gameplay key or button release; never synthesizes a release on close.
     *
     * @param id Unique registration name on the selected input device(s).
     * @param key Control or wildcard to observe.
     * @param action Receives the actual physical control.
     */
    fun onRelease(id: String, key: KeyCode, action: (KeyCode) -> Unit) {
        registerKey(KeyBinding(id, key, released = action))
    }

    /**
     * Receive gameplay wheel displacement along both axes.
     *
     * @param id Unique registration name on the mouse.
     * @param action Receives the horizontal and vertical displacement.
     */
    fun onScroll(id: String, action: (Double, Double) -> Unit) {
        register(ScrollBinding(id, action), keyboard = false, mouse = true)
    }

    /**
     * Run [action] when a delivered press completes the chord, regardless of which control is pressed last.
     * Keyboard and mouse controls may be combined; these are the devices exposed by [InputEngine],
     * not IDs for individual physical keyboards or mice. Wildcards, scrolling and duplicate controls are rejected.
     *
     * @param id Unique registration name on all devices used by the chord.
     * @param first First required control.
     * @param second Second required control.
     * @param others Additional required controls.
     * @param action Callback for a completed chord.
     */
    fun onChord(id: String, first: KeyCode, second: KeyCode, vararg others: KeyCode, action: () -> Unit) {
        val controls = buildSet {
            add(first)
            add(second)
            addAll(others)
        }
        require(controls.size == others.size + 2 && controls.all { it.keyType != KeyType.UNKNOWN && KeyCode.fromPhysicalId(it.id) == it }) {
            "A chord requires distinct physical keys or buttons"
        }
        register(ChordBinding(id, controls, action), controls.any { it.keyType == KeyType.KEY }, controls.any { it.keyType == KeyType.MOUSE })
    }

    private fun registerKey(binding: KeyBinding) {
        val key = binding.key
        require(key != KeyCode.UNKNOWN && key != KeyCode.MOUSE_SCROLL) { "Expected a key, button or wildcard; use onScroll for wheels" }
        register(binding, key == KeyCode.ANY || key.keyType == KeyType.KEY, key == KeyCode.ANY || key.keyType == KeyType.MOUSE)
    }

    private fun register(binding: BindingLike, keyboard: Boolean, mouse: Boolean) {
        check(!closed) { "Input bindings are closed" }
        require(binding.id.isNotBlank()) { "A binding needs a non-blank ID" }
        val start = registrations.size

        try {
            val keys = if (keyboard) engine.keyboard.bindingProcessor else null
            if (keys != null) attach(keys, binding)
            if (mouse) {
                val buttons = engine.mouse.bindingProcessor
                if (buttons !== keys) attach(buttons, binding)
            }
        } catch (failure: Throwable) {
            release(start, failure)
            throw failure
        }
    }

    private fun attach(processor: BindingProcessor, binding: BindingLike) {
        require(processor[binding.id] == null) { "Binding '${binding.id}' is already registered" }
        registrations.add(Registration(processor, binding))
        processor.bind(binding)
    }

    /**
     * Remove only this scope's registrations, in reverse order. Safe to call repeatedly.
     */
    override fun close() {
        if (closed) return
        closed = true
        release(0, null)?.let { throw it }
    }

    private fun release(start: Int, primary: Throwable?): Throwable? {
        var failure = primary
        while (registrations.size > start) {
            val (processor, binding) = registrations.removeLast()
            try {
                if (processor[binding.id] === binding) processor.unbind(binding)
            } catch (cleanup: Throwable) {
                if (failure == null) failure = cleanup else if (cleanup !== failure) failure.addSuppressed(cleanup)
            }
        }
        return failure
    }

    private data class Registration(val processor: BindingProcessor, val binding: BindingLike)

    private class KeyBinding(
        override val id: String,
        override val key: KeyCode,
        private val pressed: ((KeyCode) -> Unit)? = null,
        private val released: ((KeyCode) -> Unit)? = null,
    ) : Binding {

        override fun onPress(key: KeyCode) {
            pressed?.invoke(key)
        }

        override fun onRelease(key: KeyCode) {
            released?.invoke(key)
        }
    }

    private class ScrollBinding(override val id: String, private val action: (Double, Double) -> Unit) : MouseBinding {

        override val key = KeyCode.MOUSE_SCROLL

        override fun onScroll(xOffset: Double, yOffset: Double) {
            action(xOffset, yOffset)
        }
    }

    private class ChordBinding(override val id: String, override val keys: Set<KeyCode>, private val action: () -> Unit) : MultiBinding {

        override fun onPress() {
            action()
        }
    }
}

/**
 * Install named gameplay bindings as a group. A configuration failure rolls back only this group's bindings.
 * The returned scope unregisters them on close; handles do not capture or consume global window events.
 *
 * @param configure Registrations for this feature.
 * @return An owned group that must be closed when the feature detaches.
 */
fun InputEngine.bindings(configure: InputBindings.() -> Unit): InputBindings {
    val scope = InputBindings(this)
    try {
        scope.configure()
    } catch (failure: Throwable) {
        val cleanup = runCatching { scope.close() }.exceptionOrNull()
        if (cleanup != null && cleanup !== failure) failure.addSuppressed(cleanup)
        throw failure
    }
    return scope
}
