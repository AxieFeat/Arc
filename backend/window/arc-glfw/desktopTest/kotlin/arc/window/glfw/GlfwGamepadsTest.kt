package arc.window.glfw

import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import arc.input.gamepad.SampledGamepad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWGamepadState
import org.lwjgl.glfw.GLFWJoystickCallback
import org.lwjgl.system.MemoryStack

class GlfwGamepadsTest {

    @Test
    fun mapsNativeStateAndTriggers() {
        val pad = SampledGamepad("test")
        val axes = FloatArray(GamepadAxis.entries.size)
        MemoryStack.stackPush().use { stack ->
            val native = GLFWGamepadState.calloc(stack)
            native.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER, -1f)
            native.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER, 1f)
            native.buttons(GLFW.GLFW_GAMEPAD_BUTTON_B, GLFW.GLFW_PRESS.toByte())
            GlfwGamepads.publish(native, pad, axes)
            assertFalse(pad.pressed(GamepadButton.EAST))
            assertTrue(pad.down(GamepadButton.EAST))
            assertEquals(0f, pad[GamepadAxis.LEFT_TRIGGER])
            assertEquals(1f, pad[GamepadAxis.RIGHT_TRIGGER])
            native.buttons(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT, GLFW.GLFW_PRESS.toByte())
            native.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER, 0f)
            GlfwGamepads.publish(native, pad, axes)
            assertEquals(0.5f, pad[GamepadAxis.LEFT_TRIGGER])
            assertTrue(pad.pressed(GamepadButton.DPAD_RIGHT))
        }
    }

    @Test
    fun callbackPreservesOwner() {
        GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_NULL)
        GlfwRuntime.acquire()
        try {
            var calls = 0
            GLFWJoystickCallback.create { _, _ -> calls++ }.use { previous ->
                val original = GLFW.glfwSetJoystickCallback(previous)
                try {
                    GlfwWindowBackend.openGamepads().use { first ->
                        val initial = GlfwGamepadEvents.epoch(GLFW.GLFW_JOYSTICK_1)
                        GlfwWindowBackend.openGamepads().use { second ->
                            val shared = checkNotNull(GLFW.glfwSetJoystickCallback(null))
                            GLFW.glfwSetJoystickCallback(shared)
                            shared.invoke(GLFW.GLFW_JOYSTICK_1, GLFW.GLFW_DISCONNECTED)
                            shared.invoke(GLFW.GLFW_JOYSTICK_1, GLFW.GLFW_CONNECTED)
                            assertEquals(initial + 2, GlfwGamepadEvents.epoch(GLFW.GLFW_JOYSTICK_1))
                            assertEquals(2, calls)
                            second.poll()
                        }
                        first.poll()
                    }
                    val restored = GLFW.glfwSetJoystickCallback(null)
                    assertEquals(previous.address(), restored?.address())
                } finally {
                    GLFW.glfwSetJoystickCallback(original)
                }
            }
        } finally {
            GlfwRuntime.release()
            GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_ANY_PLATFORM)
        }
    }
}
