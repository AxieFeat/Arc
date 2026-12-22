# Per-controller input

GLFW and SDL windows expose standardized gamepads through the ordinary input engine. No controller subsystem starts until gamepads are requested. After pumping window events, call `poll()` once per input frame, then read every player's buttons and axes from that same sample.

```kotlin
import arc.input.InputEngine
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import arc.input.gamepad.GamepadId

class PlayerControls {
    private var assigned: GamepadId? = null

    fun update(input: InputEngine) {
        val pads = input.gamepads
        pads.poll()

        if (assigned == null) {
            assigned = pads.connected.firstOrNull { it.pressed(GamepadButton.START) }?.id
        }
        val pad = assigned?.let { pads[it] } ?: return
        val steering = pad[GamepadAxis.LEFT_X]
        val accelerate = pad[GamepadAxis.RIGHT_TRIGGER]
        val jump = pad.pressed(GamepadButton.SOUTH)
        // Apply this connection's controls to this player.
    }
}
```

Sticks are in `[-1, 1]`, positive right/down; triggers are in `[0, 1]`. Arc applies no dead zone. A held button on the first sample is down but not a fresh press. Disconnect neutralizes the retired device without fabricating a release. Reconnection yields a new ID even when the name or native slot is reused; applications choose whether/how to let a player rejoin. A name is a label, not a serial number. Input is physical, not filtered by keyboard/mouse UI capture. Nonstandard joysticks without a gamepad mapping do not appear.

Obtain gamepads from an already hooked `WindowInputEngine`, or supply a `Gamepads.Source` to an event-only transport. Unhooking or closing that window releases its independent session and native references. Session operations belong to the window thread. Unsupported hosts expose `Gamepads.NONE`; this API does not claim per-device identity for physical keyboards or mice.

SDL enumerates on first poll and after gamepad hotplug events. GLFW shares one joystick callback across Arc sessions, chains the callback previously installed by the host, and restores it when the last session closes. Do not replace Arc's joystick callback while these sessions are active if you need reliable same-slot reconnect detection.
