package arc.input.gamepad

/**
 * Physical controller polling for one host session, independent of keyboard/mouse UI masking.
 * Call [poll] once after the window event pump, then read all players from the same sample.
 * Initial connection does not synthesize button presses. Short transitions between polls
 * cannot be recovered. An unavailable backend exposes [NONE].
 */
interface Gamepads {

    /** Current read-only list of connected, standardized devices. Names and list positions can repeat or change. */
    val connected: List<Gamepad>

    /** Refresh connections and advance edge detection by one sample on the window thread. */
    fun poll()

    /**
     * @param id Identity retained since an earlier poll.
     * @return The same connection if still present, otherwise null.
     */
    operator fun get(id: GamepadId): Gamepad? = connected.firstOrNull { it.id === id }

    /** An owning session returned by a native [Source]; close on the opening thread. */
    interface Session : Gamepads, AutoCloseable

    /** Optional host capability which opens an independent, caller-owned controller session. */
    fun interface Source {

        /**
         * @return Owned session with no sampled devices until its first poll.
         */
        fun openGamepads(): Session
    }

    companion object {

        /** Neutral controller source for unhooked input or unsupported window backends. */
        val NONE: Gamepads = object : Gamepads {

            override val connected: List<Gamepad> = emptyList()

            override fun poll() = Unit
        }
    }
}
