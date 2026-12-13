package arc.input

import arc.input.mouse.MouseInput
import arc.window.PointerMotion
import arc.window.WindowEvents
import korlibs.math.geom.Vector2F

internal class WindowMouse(
    private val events: () -> WindowEvents?,
    override val bindingProcessor: WindowBindings
) : MouseInput {

    private var generation = -1L
    private var movement = ZERO
    private var lastX = 0.0
    private var lastY = 0.0

    override var previousPosition = ZERO
        private set
    override var position = ZERO
    override val displayVec: Vector2F
        get() = if (generation == events()?.pointerGeneration) movement else ZERO

    override fun isPressed(key: KeyCode): Boolean {
        return key.keyType == KeyType.MOUSE && events()?.gameplayButtonDown(key.id) == true
    }

    override fun isReleased(key: KeyCode) = key.keyType == KeyType.MOUSE && !isPressed(key)

    fun move(event: PointerMotion) {
        val current = events()?.pointerGeneration ?: return
        previousPosition = position
        position = Vector2F(event.x.toFloat(), event.y.toFloat())

        // Only absolute motion needs a new origin. Relative devices already report a displacement.
        if (generation != current) {
            generation = current
            previousPosition = position
            movement = event.relative ?: ZERO
        } else {
            movement += event.relative ?: Vector2F((event.x - lastX).toFloat(), (event.y - lastY).toFloat())
        }
        lastX = event.x
        lastY = event.y
    }

    override fun reset() {
        movement = ZERO
    }

    override fun resetTracking() {
        generation = -1L
        reset()
    }

    fun clear() {
        position = ZERO
        previousPosition = ZERO
        resetTracking()
    }

    companion object {

        private val ZERO = Vector2F(0f, 0f)
    }
}
