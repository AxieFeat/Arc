# Per-controller input

GLFW and SDL windows expose standardized gamepads through the ordinary input engine. No controller subsystem starts until gamepads are requested. After pumping window events, call `poll()` once per input frame, then read every player's buttons and axes from that same sample.

```kotlin
import arc.input.InputEngine
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import arc.input.gamepad.GamepadId
import arc.input.gamepad.Gamepads

class PlayerControls {
    var assigned: GamepadId? = null

    fun update(pads: Gamepads) {
        val pad = assigned?.let { pads[it] } ?: return
        val steering = pad[GamepadAxis.LEFT_X]
        val accelerate = pad[GamepadAxis.RIGHT_TRIGGER]
        val jump = pad.pressed(GamepadButton.SOUTH)
        // Apply this connection's controls to this player.
    }
}

fun updatePlayers(input: InputEngine, players: List<PlayerControls>) {
    val pads = input.gamepads
    pads.poll() // Once for all players, not once per player.
    for (pad in pads.connected) {
        if (pad.pressed(GamepadButton.START) && players.none { it.assigned === pad.id }) {
            players.firstOrNull { it.assigned == null }?.assigned = pad.id
        }
    }
    for (player in players) player.update(pads)
}
```

Sticks are in `[-1, 1]`, positive right/down; triggers are in `[0, 1]`. Arc applies no dead zone. A held button on the first sample is down but not a fresh press. Disconnect neutralizes the retired device without fabricating a release. Reconnection yields a new ID even when the name or native slot is reused; applications choose whether/how to let a player rejoin. A name is a label, not a serial number. Input is physical, not filtered by keyboard/mouse UI capture. Nonstandard joysticks without a gamepad mapping do not appear.

Obtain gamepads from an already hooked `WindowInputEngine`, or supply a `Gamepads.Source` to an event-only transport. Unhooking or closing that window releases its independent session and native references. Session operations belong to the window thread. Unsupported hosts expose `Gamepads.NONE`; this API does not claim per-device identity for physical keyboards or mice.

SDL enumerates on the first poll, on gamepad hotplug events, and when a connected handle disappears. If an enumerated device temporarily refuses to open, later polls retry only its ID; healthy devices are not reopened or re-enumerated for the retry.

GLFW has a single process-wide joystick callback. Install any host callback **before** opening Arc gamepad sessions so Arc can chain it and restore it on final close. Replacing the callback while sessions are active is unsupported: Arc can miss newly connected controllers and cannot guarantee fresh identities if a slot disconnects and reconnects between polls. If the host must change callbacks, close all Arc gamepad sessions first, install the new callback, then reopen the sessions.
