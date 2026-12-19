package arc.window

/**
 * This interface represents the event handler of a window.
 */
interface WindowHandler {

    /**
     * Handles the focus state of a window.
     *
     * @param focus Whether the window currently has input focus.
     */
    fun focus(focus: Boolean) {}

    /**
     * Handles the resize of a window.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     */
    fun resize(width: Int, height: Int) {}

    /**
     * Handles the event triggered when the cursor enters the window area.
     */
    fun cursorEntered() {}

    /**
     * Handles the event triggered when the cursor leaves the window area.
     */
    fun cursorLeaved() {}

    /**
     * Handles cursor moving in a window.
     *
     * @param x Horizontal coordinate.
     * @param y Vertical coordinate.
     */
    fun cursorMove(x: Double, y: Double) {}

    /**
     * Handles cursor scrolling in a window.
     *
     * @param x Horizontal wheel displacement.
     * @param y Vertical wheel displacement.
     */
    fun scroll(x: Double, y: Double) {}

    /**
     * Handles moving of a window.
     *
     * @param x Horizontal coordinate.
     * @param y Vertical coordinate.
     */
    fun windowMove(x: Int, y: Int) {}
}
