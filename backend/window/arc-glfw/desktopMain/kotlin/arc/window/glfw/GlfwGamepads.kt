package arc.window.glfw

import arc.input.gamepad.Gamepad
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import arc.input.gamepad.Gamepads
import arc.input.gamepad.SampledGamepad
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWGamepadState
import org.lwjgl.system.MemoryStack

internal class GlfwGamepads private constructor() : Gamepads.Session {

    private val states = arrayOfNulls<SampledGamepad>(GLFW.GLFW_JOYSTICK_LAST + 1)
    private val epochs = LongArray(states.size)
    private val axes = FloatArray(GamepadAxis.entries.size)
    private var closed = false

    override var connected: List<Gamepad> = emptyList()
        private set

    override fun poll() {
        check(!closed) { "Gamepad session is closed" }
        GlfwRuntime.checkThread()
        var changed = false
        MemoryStack.stackPush().use { stack ->
            val snapshot = GLFWGamepadState.malloc(stack)
            for (slot in states.indices) {
                val available = GLFW.glfwJoystickIsGamepad(slot) && GLFW.glfwGetGamepadState(slot, snapshot)
                val epoch = GlfwGamepadEvents.epoch(slot)
                var state = states[slot]
                if (state != null && (!available || epoch != epochs[slot])) {
                    state.disconnect()
                    state = null
                    states[slot] = null
                    changed = true
                }
                if (!available) continue
                if (state == null) {
                    state = SampledGamepad(GLFW.glfwGetGamepadName(slot) ?: "Gamepad")
                    states[slot] = state
                    epochs[slot] = epoch
                    changed = true
                }
                publish(snapshot, state, axes)
            }
        }
        if (changed) connected = buildList { states.filterNotNullTo(this) }
    }

    override fun close() {
        if (closed) return
        GlfwRuntime.checkThread()
        closed = true
        states.forEach { it?.disconnect() }
        states.fill(null)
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
