package arc.window.glfw

import arc.input.gamepad.Gamepad
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import arc.input.gamepad.Gamepads
import arc.input.gamepad.SampledGamepad
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWGamepadState

internal class GlfwGamepads private constructor() : Gamepads.Session {

    private val states = arrayOfNulls<SampledGamepad>(GLFW.GLFW_JOYSTICK_LAST + 1)
    private val epochs = LongArray(states.size) { Long.MIN_VALUE }
    private val present = BooleanArray(states.size)
    private var scratch: GLFWGamepadState? = null
    private val axes = FloatArray(GamepadAxis.entries.size)
    private var closed = false

    override var connected: List<Gamepad> = emptyList()
        private set

    override fun poll() {
        check(!closed) { "Gamepad session is closed" }
        GlfwRuntime.checkThread()
        var changed = false
        for (slot in states.indices) {
            changed = read(slot) || changed
        }
        if (changed) connected = buildList { states.filterNotNullTo(this) }
    }

    private fun read(slot: Int): Boolean {
        val epoch = GlfwGamepadEvents.epoch(slot)
        var changed = false
        if (epochs[slot] != epoch) {
            changed = retire(slot)
            present[slot] = GLFW.glfwJoystickPresent(slot)
            epochs[slot] = epoch
        }
        if (!present[slot]) return changed
        val snapshot = scratch ?: GLFWGamepadState.malloc().also { scratch = it }
        // Unmapped, physically present joysticks are queried again in case the host updates its mappings.
        val available = GLFW.glfwGetGamepadState(slot, snapshot)
        if (!available || epoch != GlfwGamepadEvents.epoch(slot)) return retire(slot) || changed
        var state = states[slot]
        if (state == null) {
            val name = GLFW.glfwGetGamepadName(slot) ?: "Gamepad"
            if (epoch != GlfwGamepadEvents.epoch(slot)) return changed
            state = SampledGamepad(name)
            states[slot] = state
            changed = true
        }
        publish(snapshot, state, axes)
        return changed
    }

    private fun retire(slot: Int): Boolean {
        val state = states[slot] ?: return false
        states[slot] = null
        state.disconnect()
        return true
    }

    override fun close() {
        if (closed) return
        GlfwRuntime.checkThread()
        closed = true
        states.forEach { it?.disconnect() }
        states.fill(null)
        scratch?.free()
        scratch = null
        connected = emptyList()
        try {
            GlfwGamepadEvents.release()
        } finally {
            GlfwRuntime.release()
        }
    }

    companion object {

        fun open(): GlfwGamepads {
            val session = GlfwGamepads()
            GlfwRuntime.acquire()
            try {
                GlfwGamepadEvents.acquire()
            } catch (failure: Throwable) {
                GlfwRuntime.release()
                throw failure
            }
            return session
        }

        internal fun publish(snapshot: GLFWGamepadState, state: SampledGamepad, axes: FloatArray) {
            // Arc uses the standardized GLFW physical button and axis ordering.
            var buttons = 0
            for (index in GamepadButton.entries.indices) {
                if (snapshot.buttons(index).toInt() == GLFW.GLFW_PRESS) buttons = buttons or (1 shl index)
            }
            for (index in axes.indices) {
                val value = snapshot.axes(index)
                axes[index] = if (index >= GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER) (value + 1f) * 0.5f else value
            }
            state.sample(buttons, axes)
        }
    }
}
