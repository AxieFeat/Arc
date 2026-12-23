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
     * Classifies bounds for hierarchical culling. A [FrustumIntersection.INSIDE]
     * node can accept all descendants contained by those same bounds.
     *
     * @param aabb Bounds in the same space as the frustum.
     * @return Conservative classification; legacy implementations may return INTERSECTING for visible bounds.
     */
    fun classifyBox(aabb: AABB): FrustumIntersection = classifyBox(
        aabb.min.x, aabb.min.y, aabb.min.z,
        aabb.max.x, aabb.max.y, aabb.max.z
    )

    /**
     * Classifies bounds without constructing an AABB.
     *
     * @param minX Lower bound along the X axis.
     * @param minY Lower bound along the Y axis.
     * @param minZ Lower bound along the Z axis.
     * @param maxX Upper bound along the X axis.
     * @param maxY Upper bound along the Y axis.
     * @param maxZ Upper bound along the Z axis.
     * @return Conservative classification; INSIDE includes touching clip planes.
     */
    fun classifyBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ): FrustumIntersection {
        return if (isBoxInFrustum(minX, minY, minZ, maxX, maxY, maxZ)) FrustumIntersection.INTERSECTING
        else FrustumIntersection.OUTSIDE
    }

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

    /**
     * Updates the frustum from a matrix with an explicit clip-depth convention.
     * The horizontal and vertical clip intervals remain -w through +w.
     *
     * @param matrix Combined projection and view transform.
     * @param depthRange Clip-space depth convention of the matrix.
     * @throws UnsupportedOperationException If a custom frustum does not support [depthRange].
     */
    fun update(matrix: Matrix4, depthRange: ClipDepthRange) {
        if (depthRange != ClipDepthRange.NEGATIVE_ONE_TO_ONE) {
            throw UnsupportedOperationException("This frustum only supports negative-one-to-one clip depth")
        }
        update(matrix)
    }
}
