package arc.window.sdl

import arc.input.gamepad.Gamepad
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.Gamepads
import arc.input.gamepad.SampledGamepad
import arc.window.WindowException
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLGamepad
import org.lwjgl.sdl.SDLInit
import org.lwjgl.sdl.SDLStdinc.SDL_free
import org.lwjgl.system.MemoryUtil.NULL

/** One SDL reference per session; all state and handles belong to the window thread. */
internal class SdlGamepads private constructor(private val openHandle: (Int) -> Long) : Gamepads.Session {

    private class Entry(val handle: Long, val state: SampledGamepad)

    private val devices = mutableMapOf<Int, Entry>()
    private val pending = mutableSetOf<Int>()
    private val axes = FloatArray(GamepadAxis.entries.size)
    private var revision = -1L
    private var closed = false

    override var connected: List<Gamepad> = emptyList()
        private set

    override fun poll() {
        check(!closed) { "Gamepad session is closed" }
        SdlRuntime.checkThread()
        SDLGamepad.SDL_UpdateGamepads()
        var changed = retireDisconnected()
        if (revision != SdlRuntime.gamepadRevision || changed) {
            changed = discover() || changed
            revision = SdlRuntime.gamepadRevision
        } else {
            changed = retryPending()
        }
        for (entry in devices.values) {
            sample(entry)
        }
        if (changed) connected = buildList(devices.size) { devices.values.forEach { add(it.state) } }
    }

    private fun retireDisconnected(): Boolean {
        var changed = false
        val entries = devices.values.iterator()
        while (entries.hasNext()) {
            val entry = entries.next()
            if (!SDLGamepad.SDL_GamepadConnected(entry.handle)) {
                entries.remove()
                entry.state.disconnect()
                SDLGamepad.SDL_CloseGamepad(entry.handle)
                changed = true
            }
        }
        return changed
    }

    private fun discover(): Boolean {
        val ids = SDLGamepad.SDL_GetGamepads() ?: throw WindowException("SDL_GetGamepads failed: ${SDL_GetError()}")
        var changed = false
        try {
            pending.clear()
            for (index in ids.position() until ids.limit()) {
                val id = ids[index]
                if (id in devices) continue
                if (attach(id)) changed = true else pending.add(id)
            }
        } finally {
            SDL_free(ids)
        }
        return changed
    }

    private fun retryPending(): Boolean {
        if (pending.isEmpty()) return false
        var changed = false
        val ids = pending.iterator()
        while (ids.hasNext()) {
            val id = ids.next()
            if (!SDLGamepad.SDL_IsGamepad(id)) {
                ids.remove()
            } else if (attach(id)) {
                ids.remove()
                changed = true
            }
        }
        return changed
    }

    private fun attach(id: Int): Boolean {
        val handle = openHandle(id)
        if (handle == NULL) return false // A controller can disappear during enumeration.
        try {
            val state = SampledGamepad(SDLGamepad.SDL_GetGamepadName(handle) ?: "Gamepad")
            devices[id] = Entry(handle, state)
        } catch (failure: Throwable) {
            SDLGamepad.SDL_CloseGamepad(handle)
            throw failure
        }
        return true
    }

    private fun sample(entry: Entry) {
        var buttons = 0
        for (index in BUTTONS.indices) {
            if (SDLGamepad.SDL_GetGamepadButton(entry.handle, BUTTONS[index])) buttons = buttons or (1 shl index)
        }
        for (index in AXES.indices) {
            val raw = SDLGamepad.SDL_GetGamepadAxis(entry.handle, AXES[index]).toInt()
            axes[index] = if (raw < 0) raw / -Short.MIN_VALUE.toFloat() else raw / Short.MAX_VALUE.toFloat()
        }
        entry.state.sample(buttons, axes)
    }

    override fun close() {
        if (closed) return
        SdlRuntime.checkThread()
        closed = true
        for (entry in devices.values) {
            entry.state.disconnect()
            SDLGamepad.SDL_CloseGamepad(entry.handle)
        }
        devices.clear()
        pending.clear()
        connected = emptyList()
        try {
            SDLInit.SDL_QuitSubSystem(SDLInit.SDL_INIT_GAMEPAD)
        } finally {
            SdlRuntime.release()
        }
    }

    companion object {

        private val BUTTONS = intArrayOf(
            SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH, SDLGamepad.SDL_GAMEPAD_BUTTON_EAST,
            SDLGamepad.SDL_GAMEPAD_BUTTON_WEST, SDLGamepad.SDL_GAMEPAD_BUTTON_NORTH,
            SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_SHOULDER, SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER,
            SDLGamepad.SDL_GAMEPAD_BUTTON_BACK, SDLGamepad.SDL_GAMEPAD_BUTTON_START, SDLGamepad.SDL_GAMEPAD_BUTTON_GUIDE,
            SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_STICK, SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_STICK,
            SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_UP, SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_RIGHT,
            SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_DOWN, SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_LEFT
        )
        private val AXES = intArrayOf(
            SDLGamepad.SDL_GAMEPAD_AXIS_LEFTX, SDLGamepad.SDL_GAMEPAD_AXIS_LEFTY,
            SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTX, SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTY,
            SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER
        )

        fun open(openHandle: (Int) -> Long = SDLGamepad::SDL_OpenGamepad): SdlGamepads {
            val session = SdlGamepads(openHandle)
            SdlRuntime.acquire()
            try {
                checkSdl(SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_GAMEPAD), "SDL gamepad initialization")
            } catch (failure: Throwable) {
                SdlRuntime.release()
                throw failure
            }
            return session
        }
    }
}
