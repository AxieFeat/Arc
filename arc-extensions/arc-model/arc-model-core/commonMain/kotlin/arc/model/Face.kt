package arc.model

import korlibs.math.geom.Vector3F

/**
 * Represents a directional face in a 3D coordinate system.
 *
 * North points along negative Z and south points along positive Z.
 *
 * @property normal Unit vector pointing out of the face.
 */
enum class Face(
    val normal: Vector3F
) {

    NORTH(Vector3F(0f, 0f, -1f)),
    EAST(Vector3F(1f, 0f, 0f)),
    SOUTH(Vector3F(0f, 0f, 1f)),
    WEST(Vector3F(-1f, 0f, 0f)),
    UP(Vector3F(0f, 1f, 0f)),
    DOWN(Vector3F(0f, -1f, 0f))
}
