package arc.input.gamepad

/** A pair of standardized analog stick channels. */
enum class GamepadStick(
    /** Horizontal channel, positive to the right. */
    val horizontal: GamepadAxis,
    /** Vertical channel, positive down. */
    val vertical: GamepadAxis
) {

    /** Left analog stick. */
    LEFT(GamepadAxis.LEFT_X, GamepadAxis.LEFT_Y),

    /** Right analog stick. */
    RIGHT(GamepadAxis.RIGHT_X, GamepadAxis.RIGHT_Y)
}
