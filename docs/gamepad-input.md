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

## Optional analog filtering

The raw operators continue returning the sampled standardized values. Use an
explicitly configured dead zone when reading gameplay movement or trigger
pressure; other features can use the raw sample independently.

```kotlin
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadStick
import arc.input.gamepad.axis
import arc.input.gamepad.stick

val movement = pad.stick(GamepadStick.LEFT, deadZone = 0.18f)
val brake = pad.axis(GamepadAxis.LEFT_TRIGGER, deadZone = 0.05f)
```

The stick helper uses a radial threshold and rescales the remaining travel
continuously, preserving diagonal direction with a maximum magnitude of one.
The single-axis helper applies a signed threshold to stick channels and keeps
triggers nonnegative. Nonfinite raw samples are neutral; the configured dead
zone must be in [0, 1). Filtering never modifies raw input or another player's
connection.

For reusable callback declarations, bind a control scope to the assigned
connection object itself:

```kotlin
import arc.input.gamepad.controls

val playerControls = pad.controls {
    onPress(GamepadButton.SOUTH) { jump() }
    onAxis(GamepadAxis.RIGHT_TRIGGER, deadZone = 0.05f) { accelerate(it) }
    onStick(GamepadStick.LEFT, deadZone = 0.18f) { move(it) }
}

// After polling all gamepads once per frame:
playerControls.dispatch()
```

The scope owns no native registrations and invokes only its specified
connection. Call it once per sampled frame. Analog callbacks receive zero
after disconnect, button callbacks do not synthesize edges, and a replacement
controller never inherits the scope. Discarding the scope stops dispatch, and
callback exceptions propagate normally.
