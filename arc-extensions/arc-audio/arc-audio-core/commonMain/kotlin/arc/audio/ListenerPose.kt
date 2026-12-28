package arc.audio

import korlibs.math.geom.Vector3F
import kotlin.math.abs

/**
 * A right-handed listener pose. The default looks down negative Z with positive Y up.
 *
 * @property position Finite world coordinates in the same units as [Sound.position].
 * @property forward Unit viewing direction.
 * @property up Unit direction perpendicular to [forward].
 * @throws IllegalArgumentException For non-finite components or deviations greater than
 * 0.0001 in squared unit lengths or the absolute dot product.
 */
data class ListenerPose(
    val position: Vector3F = Vector3F.ZERO,
    val forward: Vector3F = Vector3F(0f, 0f, -1f),
    val up: Vector3F = Vector3F(0f, 1f, 0f),
) {

    init {
        require(position.x.isFinite() && position.y.isFinite() && position.z.isFinite()) { "Listener position must be finite" }
        require(abs(dot(forward, forward) - 1f) <= TOLERANCE) { "Listener forward must be a finite unit vector" }
        require(abs(dot(up, up) - 1f) <= TOLERANCE) { "Listener up must be a finite unit vector" }
        require(abs(dot(forward, up)) <= TOLERANCE) { "Listener directions must be perpendicular" }
    }

    private companion object {

        const val TOLERANCE = 0.0001f

        fun dot(first: Vector3F, second: Vector3F): Float =
            first.x * second.x + first.y * second.y + first.z * second.z
    }
}
