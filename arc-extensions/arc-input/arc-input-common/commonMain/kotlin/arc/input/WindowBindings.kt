package arc.input

import arc.input.mouse.MouseBinding
import arc.window.KeyAction
import arc.window.PointerWheel
import kotlin.concurrent.Volatile

internal class WindowBindings(
    private val wildcard: KeyCode,
    private val engine: InputEngine,
    private val dispatch: ((() -> Unit) -> Unit)?,
) : BindingProcessor {

    private class Registration(val binding: BindingLike) {

        @Volatile
        var active = true
    }

    private val byId = mutableMapOf<String, Registration>()
    private var entries = emptyList<Registration>()
    private var snapshot: List<BindingLike>? = emptyList()

    @Volatile
    private var generation = 0L

    override val bindings: List<BindingLike>
        get() = snapshot ?: buildList(entries.size) {
            for (entry in entries) {
                add(entry.binding)
            }
        }.also { snapshot = it }

    override fun bind(binding: BindingLike) {
        if (binding.id in byId) return

        val entry = Registration(binding)
        byId[binding.id] = entry
        entries = entries + entry
        snapshot = null
    }

    override fun unbind(binding: BindingLike) {
        val entry = byId[binding.id] ?: return
        if (entry.binding == binding) remove(entry)
    }

    override fun unbind(id: String) {
        byId[id]?.let(::remove)
    }

    override fun get(id: String): BindingLike? = byId[id]?.binding

    private fun remove(entry: Registration) {
        entry.active = false
        byId.remove(entry.binding.id)
        entries = entries - entry
        snapshot = null
    }

    fun detach() {
        // Registrations survive a window change, but work already queued by the old stream must not.
        generation++
    }

    fun update(id: Int, action: KeyAction) {
        if (action == KeyAction.REPEAT || entries.isEmpty()) return
        val key = KeyCode.fromPhysicalId(id)
        if (key.keyType != wildcard.keyType) return

        forEachActive { entry, stream ->
            when (val binding = entry.binding) {
                is Binding -> if (matches(binding.key, key)) {
                    execute(entry, stream) {
                        if (action == KeyAction.PRESS) binding.onPress(key) else binding.onRelease(key)
                    }
                }
                is MultiBinding -> if (action == KeyAction.PRESS && key in binding.keys && binding.keys.all(::pressed)) {
                    execute(entry, stream) { binding.onPress() }
                }
            }
        }
    }

    fun scroll(event: PointerWheel) {
        forEachActive { entry, stream ->
            val binding = entry.binding
            if (binding is MouseBinding && matches(binding.key, KeyCode.MOUSE_SCROLL)) {
                execute(entry, stream) { binding.onScroll(event.deltaX, event.deltaY) }
            }
        }
    }

    private inline fun forEachActive(action: (Registration, Long) -> Unit) {
        val stream = generation
        for (entry in entries) {
            if (generation != stream) return
            if (entry.active) action(entry, stream)
        }
    }

    private fun matches(binding: KeyCode, key: KeyCode): Boolean {
        return binding == key || binding == wildcard || binding == KeyCode.ANY
    }

    private fun pressed(key: KeyCode) = engine.keyboard.isPressed(key) || engine.mouse.isPressed(key)

    private inline fun execute(entry: Registration, stream: Long, crossinline callback: () -> Unit) {
        if (dispatch == null) callback() else dispatch.invoke {
            if (entry.active && generation == stream) callback()
        }
    }
}
