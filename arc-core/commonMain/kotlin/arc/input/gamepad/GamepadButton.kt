package arc.input.gamepad

/**
 * Standardized button positions, independent of the labels printed on a controller.
 */
enum class GamepadButton {

    /** Lower face button. */
    SOUTH,

    /** Right face button. */
    EAST,

    /** Left face button. */
    WEST,

    /** Upper face button. */
    NORTH,

    /** Digital left shoulder button. */
    LEFT_BUMPER,

    /** Digital right shoulder button. */
    RIGHT_BUMPER,

    /** Back or select button. */
    BACK,

    /** Start or options button. */
    START,

    /** Guide or home button. */
    GUIDE,

    /** Left stick click. */
    LEFT_STICK,

    /** Right stick click. */
    RIGHT_STICK,

    /** Up on the directional pad. */
    DPAD_UP,

    /** Right on the directional pad. */
    DPAD_RIGHT,

    /** Down on the directional pad. */
    DPAD_DOWN,

    /** Left on the directional pad. */
    DPAD_LEFT;

    /** Bit for this button in a standardized state sample. */
    val mask: Int get() = 1 shl ordinal
}
