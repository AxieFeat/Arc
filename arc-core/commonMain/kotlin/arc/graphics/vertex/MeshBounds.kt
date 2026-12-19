package arc.graphics.vertex

import korlibs.math.geom.Vector3

/**
 * Local axis-aligned bounds.
 * @property min Lower corner.
 * @property max Upper corner.
 */
data class MeshBounds(val min: Vector3, val max: Vector3)
