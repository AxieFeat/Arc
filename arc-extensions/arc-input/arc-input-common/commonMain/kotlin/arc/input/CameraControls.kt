package arc.input

import korlibs.math.geom.Vector2F

/**
 * WASD movement, pointer look and E to toggle capture. Read once after event delivery.
 */
class CameraControls(
    private val input: InputEngine,
    captured: Boolean = true,
    private val onCapture: (Boolean) -> Unit = {}
) : AutoCloseable {

    private var active = captured

    private val capture = object : Binding {

        override val id = "arc.input.camera.capture"
        override val key = KeyCode.KEY_E

        override fun onPress(key: KeyCode) {
            active = !active
            input.mouse.resetTracking()
            onCapture(active)
        }
    }

    init {
        check(input.keyboard.bindingProcessor[capture.id] == null) { "Camera controls are already bound" }
        input.mouse.resetTracking()
        onCapture(active)
        input.keyboard.bind(capture)
    }

    /**
     * Consume this frame's accumulated movement while keeping held keys active.
     *
     * @return Current movement and pointer actions.
     */
    fun read(): CameraActions {
        val move = Vector2F(
            axis(KeyCode.KEY_D, KeyCode.KEY_A),
            axis(KeyCode.KEY_W, KeyCode.KEY_S)
        )
        val look = if (active) input.mouse.displayVec else Vector2F(0f, 0f)
        input.mouse.reset()

        return CameraActions(move, look, active)
    }

    private fun axis(positive: KeyCode, negative: KeyCode): Float {
        val forward = if (input.keyboard.isPressed(positive)) 1f else 0f
        return if (input.keyboard.isPressed(negative)) forward - 1f else forward
    }

    override fun close() {
        input.keyboard.unbind(capture)
    }
}
