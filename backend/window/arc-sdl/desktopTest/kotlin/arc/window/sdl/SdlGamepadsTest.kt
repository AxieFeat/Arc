package arc.window.sdl

import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lwjgl.sdl.SDLGamepad
import org.lwjgl.sdl.SDLInit
import org.lwjgl.sdl.SDLJoystick
import org.lwjgl.sdl.SDL_VirtualJoystickDesc
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.NULL

private const val VIRTUAL_NAME = "Arc virtual gamepad"

class SdlGamepadsTest {

    @Test
    fun separatesSameNameControllers() {
        val session = SdlRuntime.openGamepads()
        try {
            VirtualPad.open().use { left ->
                VirtualPad.open().use { right ->
                    left.button(SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH, true)
                    right.axis(SDLGamepad.SDL_GAMEPAD_AXIS_LEFTX, Short.MIN_VALUE)
                    SdlRuntime.poll()
                    session.poll()
                    val first = session.connected.single { it.name == VIRTUAL_NAME && it.down(GamepadButton.SOUTH) }
                    val second = session.connected.single { it.id !== first.id && it.name == first.name }
                    assertFalse(first.pressed(GamepadButton.SOUTH))
                    assertSame(first, session[first.id])
                    assertEquals(-1f, second[GamepadAxis.LEFT_X])
                    assertEquals(0f, second[GamepadAxis.RIGHT_TRIGGER])
                    assertFalse(second.down(GamepadButton.SOUTH))

                    right.axis(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER, Short.MAX_VALUE)
                    right.button(SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_RIGHT, true)
                    left.button(SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH, false)
                    session.poll()
                    assertTrue(second.pressed(GamepadButton.DPAD_RIGHT))
                    assertEquals(1f, second[GamepadAxis.RIGHT_TRIGGER])
                    assertTrue(first.released(GamepadButton.SOUTH))
                    session.poll()
                    assertFalse(second.pressed(GamepadButton.DPAD_RIGHT))
                    assertTrue(second.down(GamepadButton.DPAD_RIGHT))
                }
            }
        } finally {
            session.close()
        }
        assertEquals(0, SDLInit.SDL_WasInit(SDLInit.SDL_INIT_GAMEPAD))
    }

    @Test
    fun reconnectGetsFreshIdentity() {
        val session = SdlRuntime.openGamepads()
        try {
            val first = VirtualPad.open().use { pad ->
                pad.button(SDLGamepad.SDL_GAMEPAD_BUTTON_EAST, true)
                SdlRuntime.poll()
                session.poll()
                session.connected.single { it.name == VIRTUAL_NAME && it.down(GamepadButton.EAST) }
            }
            val replacement = VirtualPad.open().use { next ->
                next.button(SDLGamepad.SDL_GAMEPAD_BUTTON_EAST, true)
                SdlRuntime.poll()
                session.poll()
                val second = session.connected.single { it.name == VIRTUAL_NAME && it.down(GamepadButton.EAST) }
                assertNotSame(first.id, second.id)
                assertFalse(first.connected)
                assertFalse(first.down(GamepadButton.EAST))
                assertNull(session[first.id])
                assertFalse(second.pressed(GamepadButton.EAST))
                SdlRuntime.openGamepads().use { independent ->
                    independent.poll()
                    assertNotSame(second.id, independent.connected.single { it.name == VIRTUAL_NAME && it.down(GamepadButton.EAST) }.id)
                }
                assertTrue(SDLInit.SDL_WasInit(SDLInit.SDL_INIT_GAMEPAD) != 0)
                second
            }
            session.close()
            assertFalse(replacement.connected)
        } finally {
            session.close()
        }
    }

    @Test
    fun retriesOnlyMissingHandles() {
        val attempts = mutableListOf<Int>()
        var delayed = 0
        val session = SdlGamepads.open { id ->
            attempts.add(id)
            if (id == delayed && attempts.count { it == delayed } <= 2) NULL else SDLGamepad.SDL_OpenGamepad(id)
        }
        session.use {
            VirtualPad.open().use { ready ->
                VirtualPad.open().use { next ->
                    delayed = next.id
                    ready.button(SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH, true)
                    next.button(SDLGamepad.SDL_GAMEPAD_BUTTON_EAST, true)
                    SdlRuntime.poll()
                    session.poll()
                    val original = session.connected.single { it.name == VIRTUAL_NAME && it.down(GamepadButton.SOUTH) }
                    val revision = SdlRuntime.gamepadRevision
                    assertFalse(session.connected.any { it.name == VIRTUAL_NAME && it.down(GamepadButton.EAST) })
                    session.poll()
                    assertFalse(session.connected.any { it.name == VIRTUAL_NAME && it.down(GamepadButton.EAST) })
                    session.poll()
                    val added = session.connected.single { it.name == VIRTUAL_NAME && it.down(GamepadButton.EAST) }
                    assertFalse(added.pressed(GamepadButton.EAST))
                    repeat(4) { session.poll() }
                    assertEquals(original.id, session[original.id]?.id)
                    assertEquals(revision, SdlRuntime.gamepadRevision)
                    assertEquals(1, attempts.count { it == ready.id })
                    assertEquals(3, attempts.count { it == delayed })
                }
            }
        }
    }

    private class VirtualPad(val id: Int, private val handle: Long) : AutoCloseable {

        fun button(index: Int, held: Boolean) {
            checkSdl(SDLJoystick.SDL_SetJoystickVirtualButton(handle, index, held), "virtual button")
        }

        fun axis(index: Int, value: Short) {
            checkSdl(SDLJoystick.SDL_SetJoystickVirtualAxis(handle, index, value), "virtual axis")
        }

        override fun close() {
            try {
                checkSdl(SDLJoystick.SDL_DetachVirtualJoystick(id), "detach virtual gamepad")
            } finally {
                SDLJoystick.SDL_CloseJoystick(handle)
            }
        }

        companion object {

            fun open(): VirtualPad = MemoryStack.stackPush().use { stack ->
                val descriptor = SDL_VirtualJoystickDesc.calloc(stack)
                SDLJoystick.SDL_INIT_INTERFACE(descriptor)
                descriptor.type(SDLJoystick.SDL_JOYSTICK_TYPE_GAMEPAD.toShort())
                descriptor.naxes(GamepadAxis.entries.size.toShort())
                descriptor.nbuttons(GamepadButton.entries.size.toShort())
                descriptor.name(stack.UTF8(VIRTUAL_NAME))
                val id = SDLJoystick.SDL_AttachVirtualJoystick(descriptor)
                check(id != 0) { "Could not attach a virtual controller" }
                val handle = SDLJoystick.SDL_OpenJoystick(id)
                if (handle == NULL) {
                    SDLJoystick.SDL_DetachVirtualJoystick(id)
                    error("Could not open a virtual joystick")
                }
                VirtualPad(id, handle)
            }
        }
    }
}
