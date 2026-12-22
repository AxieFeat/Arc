package arc.window.glfw

import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWJoystickCallback

/** Shared callback so a disconnect/reconnect into the same GLFW slot never reuses a player identity. */
internal object GlfwGamepadEvents {

    private val epochs = LongArray(GLFW.GLFW_JOYSTICK_LAST + 1)
    private var sessions = 0
    private var previous: GLFWJoystickCallback? = null
    private var callback: GLFWJoystickCallback? = null

    fun epoch(slot: Int): Long = epochs[slot]

    fun acquire() {
        if (sessions == 0) {
            val installed = GLFWJoystickCallback.create { slot, event ->
                if (slot in epochs.indices) epochs[slot]++
                previous?.invoke(slot, event)
            }
            try {
                previous = GLFW.glfwSetJoystickCallback(installed)
                callback = installed
            } catch (failure: Throwable) {
                installed.free()
                throw failure
            }
        }
        sessions++
    }

    fun release() {
        if (--sessions != 0) return
        val installed = checkNotNull(callback)
        val active = GLFW.glfwSetJoystickCallback(previous)
        // Do not replace an unrelated callback installed by the host after ours.
        if (active?.address() != installed.address()) GLFW.glfwSetJoystickCallback(active)
        callback = null
        previous = null
        installed.free()
    }
}
