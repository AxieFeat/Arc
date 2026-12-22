package arc.culling

import arc.math.AABB
import korlibs.math.geom.Matrix4

private const val COLUMN_SIZE = 4
private const val CLIP_ROW = 3

internal class KorlibsFrustum : Frustum {

    // Six inward-facing clip planes, four coefficients each. Normalization is unnecessary for AABB tests.
    private val planes = FloatArray(24)
    private val matrixColumns = FloatArray(16)
    private val classificationPlanes = DoubleArray(24)
    private var validClassification = false
    private var classificationDirty = false
    private var clipDepth = ClipDepthRange.NEGATIVE_ONE_TO_ONE

    override fun isBoxInFrustum(aabb: AABB): Boolean = isBoxInFrustum(
        aabb.min.x, aabb.min.y, aabb.min.z,
        aabb.max.x, aabb.max.y, aabb.max.z
    )

    override fun isBoxInFrustum(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ): Boolean {
        for (i in planes.indices step 4) {
            val x = planes[i]
            val y = planes[i + 1]
            val z = planes[i + 2]
            if (x * (if (x >= 0f) maxX else minX) +
                y * (if (y >= 0f) maxY else minY) +
                z * (if (z >= 0f) maxZ else minZ) + planes[i + 3] < 0f
            ) return false
        }
        return true
    }

    override fun classifyBox(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ): FrustumIntersection {
        if (classificationDirty) refreshClassification()
        if (!validClassification) return FrustumIntersection.INTERSECTING
        if (!finiteRange(minX, maxX) || !finiteRange(minY, maxY) || !finiteRange(minZ, maxZ)) {
            return FrustumIntersection.INTERSECTING
        }
        var inside = true
        for (i in classificationPlanes.indices step 4) {
            val x = classificationPlanes[i]
            val y = classificationPlanes[i + 1]
            val z = classificationPlanes[i + 2]
            val offset = classificationPlanes[i + 3]
            val xMin = x * minX
            val xMax = x * maxX
            val yMin = y * minY
            val yMax = y * maxY
            val zMin = z * minZ
            val zMax = z * maxZ
            val farthest = maxOf(xMin, xMax) + maxOf(yMin, yMax) + maxOf(zMin, zMax) + offset
            if (farthest < 0.0) return FrustumIntersection.OUTSIDE
            val nearest = minOf(xMin, xMax) + minOf(yMin, yMax) + minOf(zMin, zMax) + offset
            if (nearest < 0.0) inside = false
        }
        return if (inside) FrustumIntersection.INSIDE else FrustumIntersection.INTERSECTING
    }

    override fun update(matrix: Matrix4) {
        update(matrix, ClipDepthRange.NEGATIVE_ONE_TO_ONE)
    }

    override fun update(matrix: Matrix4, depthRange: ClipDepthRange) {
        matrix.copyToColumns(matrixColumns)
        clipDepth = depthRange
        classificationDirty = true
        for (axis in 0..2) {
            val zeroNear = axis == 2 && depthRange == ClipDepthRange.ZERO_TO_ONE
            for (column in 0..3) {
                val offset = column * COLUMN_SIZE
                val clip = matrixColumns[offset + CLIP_ROW]
                val value = matrixColumns[offset + axis]
                planes[axis * 8 + column] = if (zeroNear) value else clip + value
                planes[axis * 8 + 4 + column] = clip - value
            }
        }
    }

    private fun refreshClassification() {
        classificationDirty = false
        validClassification = matrixColumns.all { it.isFinite() } && matrixColumns.any { it != 0f }
        if (!validClassification) return
        // Ordinary binary culling never pays for a second set of double planes.
        for (axis in 0..2) {
            val zeroNear = axis == 2 && clipDepth == ClipDepthRange.ZERO_TO_ONE
            for (column in 0..3) {
                val offset = column * COLUMN_SIZE
                val clip = matrixColumns[offset + CLIP_ROW].toDouble()
                val value = matrixColumns[offset + axis].toDouble()
                classificationPlanes[axis * 8 + column] = if (zeroNear) value else clip + value
                classificationPlanes[axis * 8 + 4 + column] = clip - value
            }
        }
    }
}


private fun finiteRange(minimum: Float, maximum: Float): Boolean = minimum.isFinite() && maximum.isFinite() && minimum <= maximum
