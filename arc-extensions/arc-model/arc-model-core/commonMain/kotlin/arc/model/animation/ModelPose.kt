package arc.model.animation

import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees

/**
 * Local animation offset relative to the rest pose, not a world-space transform.
 *
 * @property position Translation in model units.
 * @property rotation Euler rotation in degrees, sampled per component without shortest-arc wrapping.
 * @property scale Per-axis scale factors; one is the rest scale.
 */
data class ModelPose(
    val position: Vector3F = Vector3F.ZERO,
    val rotation: Vector3F = Vector3F.ZERO,
    val scale: Vector3F = Vector3F.ONE
) {

    /**
     * Scale and rotate around [pivot], then apply the local translation. Multiply a parent matrix on the left.
     *
     * @param pivot Group pivot in model units.
     * @return Matrix mapping a rest-space point to its posed model-space position.
     */
    fun matrix(pivot: Vector3F = Vector3F.ZERO): Matrix4 {
        if (rotation == Vector3F.ZERO && scale == Vector3F.ONE) {
            return if (position == Vector3F.ZERO) Matrix4.IDENTITY else Matrix4.translation(position.x, position.y, position.z)
        }
        return Matrix4.translation(position.x + pivot.x, position.y + pivot.y, position.z + pivot.z)
            .rotated(rotation.x.degrees, rotation.y.degrees, rotation.z.degrees)
            .scaled(scale.x, scale.y, scale.z)
            .translated(-pivot.x, -pivot.y, -pivot.z)
    }

    companion object {

        /** Neutral local transform. */
        val REST = ModelPose()
    }
}
