package arc.window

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

    /**
     * True when the host may reuse the ID.
     */
    val ended get() = phase == ContactPhase.UP || phase == ContactPhase.CANCEL
}
