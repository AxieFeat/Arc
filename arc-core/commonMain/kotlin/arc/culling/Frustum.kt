package arc.culling

import arc.math.AABB
import arc.graphics.Camera
import korlibs.math.geom.Matrix4

/**
 * This interface represents frustum culling in render.
 */
interface Frustum {

    /**
     * Is AABB in frustum.
     *
     * @param aabb Bounds in the same space as the frustum.
     *
     * @return True if the box is not completely outside the frustum.
     */
    fun isBoxInFrustum(aabb: AABB): Boolean

    /**
     * Is bounding box in frustum.
     *
     * @param minX Lower bound along the X axis.
     * @param minY Lower bound along the Y axis.
     * @param minZ Lower bound along the Z axis.
     * @param maxX Upper bound along the X axis.
     * @param maxY Upper bound along the Y axis.
     * @param maxZ Upper bound along the Z axis.
     *
     * @return True if the box is not completely outside the frustum.
     */
    fun isBoxInFrustum(minX: Float, minY: Float, minZ: Float, maxX: Float, maxY: Float, maxZ: Float): Boolean

    /**
     * Update frustum with [Camera.combined] matrices.
     *
     * @param camera Camera for updating frustum.
     */
    fun update(camera: Camera) {
        update(camera.combined)
    }

    /**
     * Update frustum with matrix.
     *
     * @param matrix Matrix for updating frustum.
     */
    fun update(matrix: Matrix4)
}
