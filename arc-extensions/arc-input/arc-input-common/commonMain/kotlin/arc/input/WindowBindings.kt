package arc.input

import arc.input.mouse.MouseBinding
import arc.window.KeyAction
import arc.window.PointerWheel

internal class WindowBindings(
    private val wildcard: KeyCode,
    private val engine: InputEngine,
    private val dispatch: ((() -> Unit) -> Unit)?
) : BindingProcessor {

    // A callback can change bindings without invalidating the current iteration.
    override var bindings = emptyList<BindingLike>()
        private set

    override fun bind(binding: BindingLike) {
        if (get(binding.id) == null) bindings = bindings + binding
    }

    override fun unbind(binding: BindingLike) {
        bindings = bindings - binding
    }

    override fun unbind(id: String) {
        get(id)?.let(::unbind)
    }

    override fun get(id: String): BindingLike? = bindings.firstOrNull { it.id == id }

    fun update(id: Int, action: KeyAction) {
        if (action == KeyAction.REPEAT || bindings.isEmpty()) return
        val key = KeyCode.fromPhysicalId(id)
        if (key.keyType != wildcard.keyType) return

        for (binding in bindings) {
            when (binding) {
                is Binding -> if (matches(binding.key, key)) {
                    execute {
                        if (action == KeyAction.PRESS) binding.onPress(key) else binding.onRelease(key)
                    }
                }
                is MultiBinding -> if (action == KeyAction.PRESS && key in binding.keys && binding.keys.all(::pressed)) {
                    execute { binding.onPress() }
                }
            }
        }
    }

    fun scroll(event: PointerWheel) {
        for (binding in bindings) {
            if (binding is MouseBinding && matches(binding.key, KeyCode.MOUSE_SCROLL)) {
                execute { binding.onScroll(event.deltaX, event.deltaY) }
            }
        }
    }

    private fun matches(binding: KeyCode, key: KeyCode): Boolean {
        return binding == key || binding == wildcard || binding == KeyCode.ANY
    }

    private fun pressed(key: KeyCode) = engine.keyboard.isPressed(key) || engine.mouse.isPressed(key)

    private inline fun execute(crossinline callback: () -> Unit) {
        if (dispatch == null) callback() else dispatch.invoke { callback() }
    }
}
