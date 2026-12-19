package arc.window

/** A gesture retains its pointer ID through its final UP or CANCEL event. */
enum class ContactPhase {

    /** Initial contact. */
    DOWN,

    /** Position changed. */
    MOVE,

    /** Normal release. */
    UP,

    /** The system interrupted this gesture. */
    CANCEL
}

/** Source of a contact on the drawing surface. */
enum class ContactDevice {

    /** Finger on a touch screen. */
    TOUCH,

    /** Pen or stylus. */
    PEN,

    /** Mouse drag without pointer capture. */
    MOUSE
}

/**
 * Coordinates are logical pixels from the top left.
 * @property id Stable identity within this surface.
 * @property phase Current phase of the gesture.
 * @property x Horizontal position.
 * @property y Vertical position.
 * @property sequence Ordered event number.
 * @property timeNanos Monotonic host timestamp.
 * @property windowId Owning surface identity.
 * @property device Input source.
 */
data class Contact(
    val id: Long,
    val phase: ContactPhase,
    val x: Float,
    val y: Float,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long,
    val device: ContactDevice = ContactDevice.TOUCH
) : WindowEvent {

    /** True when the host may reuse the ID. */
    val ended get() = phase == ContactPhase.UP || phase == ContactPhase.CANCEL
}

/**
 * Unusable edges in logical display units.
 * @property left Left inset.
 * @property top Top inset.
 * @property right Right inset.
 * @property bottom Bottom inset.
 */
data class SafeArea(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {

    init {
        require(left >= 0f && top >= 0f && right >= 0f && bottom >= 0f)
    }
}
