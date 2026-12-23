package arc.input

import arc.graphics.Camera
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F

/**
 * Camera input for one frame, independent of the source device.
 *
 * @property move Right and forward axes.
 * @property look Accumulated horizontal and vertical displacement in logical units.
 * @property captured Whether pointer look is enabled.
 */
data class CameraActions(
    val move: Vector2F,
    val look: Vector2F,
    val captured: Boolean
) {

    /**
     * Resolve the movement on the ground plane without speeding up on diagonals.
     *
     * @param direction Forward direction of the camera.
     *
     * @return Movement vector projected onto the ground plane.
     */
    fun horizontal(direction: Vector3F): Vector3F {
        val forward = Vector3F(direction.x, 0f, direction.z)
        if (move.lengthSquared == 0f || forward.lengthSquared == 0f) return Vector3F(0f, 0f, 0f)

        val front = forward.normalized()
        val right = Vector3F(-front.z, 0f, front.x)
        val axes = if (move.lengthSquared > 1f) move.normalized else move

        return front * axes.y + right * axes.x
    }

    /**
     * Apply the displacement once. Sensitivity is in degrees per logical unit.
     *
     * @param camera Camera used by this operation.
     * @param sensitivity Degrees of rotation per logical unit of pointer movement.
     */
    fun rotate(camera: Camera, sensitivity: Float) {
        if (captured && look.lengthSquared > 0f) {
            camera.rotate(-look.y * sensitivity, look.x * sensitivity, 0f)
        }
    }
}
