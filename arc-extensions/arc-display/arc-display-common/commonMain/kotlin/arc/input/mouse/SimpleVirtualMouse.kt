package arc.input.mouse

import arc.Application
import arc.display.Display
import arc.graphics.Camera
import arc.input.KeyCode
import arc.input.KeyType
import korlibs.math.geom.Vector2F

internal class SimpleVirtualMouse(
    override val display: Display
) : VirtualMouseInput {

    override var previousPosition = OUTSIDE
        private set
    override var position = OUTSIDE
    override var displayVec = ZERO
        private set

    override fun reset() {
        displayVec = ZERO
    }

    override fun resetTracking() {
        previousPosition = OUTSIDE
        position = OUTSIDE
        reset()
    }

    override fun update(camera: Camera) {
        val ray = camera.ray
        val current = displayPoint(display.matrix, ray.origin, ray.direction, display.width, display.height)
        if (current == OUTSIDE) {
            resetTracking()
            return
        }

        previousPosition = if (position == OUTSIDE) current else position
        position = current
        displayVec += current - previousPosition
    }

    override fun isPressed(key: KeyCode): Boolean {
        if (key.keyType != KeyType.MOUSE || position == OUTSIDE) return false

        return Application.find().window.events.gameplayButtonDown(key.id)
    }

    override fun isReleased(key: KeyCode) = key.keyType == KeyType.MOUSE && !isPressed(key)

    object Factory : VirtualMouseInput.Factory {

        override fun create(display: Display): VirtualMouseInput {
            return SimpleVirtualMouse(display)
        }
    }

    companion object {

        private val ZERO = Vector2F(0f, 0f)
    }
}
