package arc.input.gamepad

/**
 * Standardized analog channels. Sticks have range [-1, 1], triggers have range [0, 1].
 */
enum class GamepadAxis {

    /** Left stick horizontal position, positive to the right. */
    LEFT_X,

    /** Left stick vertical position, positive down. */
    LEFT_Y,

    /** Right stick horizontal position, positive to the right. */
    RIGHT_X,

    /** Right stick vertical position, positive down. */
    RIGHT_Y,

    /** Left analog trigger, from released zero to fully depressed one. */
    LEFT_TRIGGER,

    /** Right analog trigger, from released zero to fully depressed one. */
    RIGHT_TRIGGER
}
