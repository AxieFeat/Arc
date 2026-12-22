package arc.graphics

import arc.math.AABB
import arc.model.animation.ModelPose
import arc.model.cube.Cube
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

/** Tight affine bounds of the same rest geometry and transforms used by the renderer. */
internal class ModelBounds {

    private var minX = Float.POSITIVE_INFINITY
    private var minY = Float.POSITIVE_INFINITY
    private var minZ = Float.POSITIVE_INFINITY
    private var maxX = Float.NEGATIVE_INFINITY
    private var maxY = Float.NEGATIVE_INFINITY
    private var maxZ = Float.NEGATIVE_INFINITY

    fun include(box: Box, parent: Matrix4) {
        val matrix = box.transform?.let { parent * it } ?: parent
        include(box.from, box.to, matrix)
    }

    fun include(lo: Vector3F, hi: Vector3F, matrix: Matrix4) {
        minX = minOf(minX, minOf(matrix.v00 * lo.x, matrix.v00 * hi.x) + minOf(matrix.v01 * lo.y, matrix.v01 * hi.y) +
                minOf(matrix.v02 * lo.z, matrix.v02 * hi.z) + matrix.v03)
        minY = minOf(minY, minOf(matrix.v10 * lo.x, matrix.v10 * hi.x) + minOf(matrix.v11 * lo.y, matrix.v11 * hi.y) +
                minOf(matrix.v12 * lo.z, matrix.v12 * hi.z) + matrix.v13)
        minZ = minOf(minZ, minOf(matrix.v20 * lo.x, matrix.v20 * hi.x) + minOf(matrix.v21 * lo.y, matrix.v21 * hi.y) +
                minOf(matrix.v22 * lo.z, matrix.v22 * hi.z) + matrix.v23)
        maxX = maxOf(maxX, maxOf(matrix.v00 * lo.x, matrix.v00 * hi.x) + maxOf(matrix.v01 * lo.y, matrix.v01 * hi.y) +
                maxOf(matrix.v02 * lo.z, matrix.v02 * hi.z) + matrix.v03)
        maxY = maxOf(maxY, maxOf(matrix.v10 * lo.x, matrix.v10 * hi.x) + maxOf(matrix.v11 * lo.y, matrix.v11 * hi.y) +
                maxOf(matrix.v12 * lo.z, matrix.v12 * hi.z) + matrix.v13)
        maxZ = maxOf(maxZ, maxOf(matrix.v20 * lo.x, matrix.v20 * hi.x) + maxOf(matrix.v21 * lo.y, matrix.v21 * hi.y) +
                maxOf(matrix.v22 * lo.z, matrix.v22 * hi.z) + matrix.v23)
    }

    fun finish(root: Matrix4): AABB {
        if (minX != Float.POSITIVE_INFINITY) return AABB.of(Vector3F(minX, minY, minZ), Vector3F(maxX, maxY, maxZ))
        val origin = root.transform(Vector3F.ZERO)
        return AABB.of(origin, origin)
    }

    class Box(cube: Cube) {

        val from = cube.from
        val to = cube.to
        val transform = if (cube.rotation == Vector3F.ZERO) null else ModelPose(rotation = cube.rotation).matrix(cube.pivot)
    }
}
