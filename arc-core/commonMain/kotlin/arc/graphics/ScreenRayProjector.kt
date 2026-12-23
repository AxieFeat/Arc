package arc.graphics

import arc.culling.ClipDepthRange
import arc.math.Ray
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F
import kotlin.jvm.JvmStatic
import kotlin.math.sqrt

/**
 * Immutable inverse view-projection snapshot for converting screen coordinates into world rays.
 * Reuse one projector for multiple picks against the same camera and viewport.
 */
class ScreenRayProjector private constructor(
    private val inverse: Matrix4,
    private val width: Float,
    private val height: Float,
    private val nearDepth: Float,
    private val middleDepth: Float
) {

    /**
     * Converts a top-left-origin pixel position into a world-space ray. Coordinates outside
     * the viewport are allowed for pointer capture and dragging.
     *
     * @param x Horizontal position in the same units as the viewport width.
     * @param y Vertical position in the same units as the viewport height.
     * @return Near-plane origin with unit direction towards the visible volume; null when unprojection is undefined.
     */
    fun rayAt(x: Float, y: Float): Ray? {
        if (!x.isFinite() || !y.isFinite()) return null
        val clipX = (2.0 * x / width - 1.0).toFloat()
        val clipY = (1.0 - 2.0 * y / height).toFloat()
        if (!clipX.isFinite() || !clipY.isFinite()) return null
        val near = inverse.transform(Vector4F(clipX, clipY, nearDepth, 1f))
        val inside = inverse.transform(Vector4F(clipX, clipY, middleDepth, 1f))
        // With opposite signs the segment crosses an undefined homogeneous point.
        if ((near.w < 0f) != (inside.w < 0f)) return null
        val start = near.worldPoint() ?: return null
        val target = inside.worldPoint() ?: return null
        val dx = target.x.toDouble() - start.x
        val dy = target.y.toDouble() - start.y
        val dz = target.z.toDouble() - start.z
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (!length.isFinite() || length == 0.0) return null
        return Ray.of(start, Vector3F(dx / length, dy / length, dz / length))
    }

    companion object {

        /**
         * Inverts a view-projection matrix once to prepare subsequent picks.
         * Samples an interior clip depth rather than the far plane, which can be at infinity.
         *
         * @param matrix Combined projection and view transform.
         * @param width Positive finite viewport width.
         * @param height Positive finite viewport height.
         * @param depthRange Clip-depth convention of [matrix].
         * @param reversedDepth Whether the matrix encodes reversed near/far depth.
         * @return Projector, or null for a singular/nonfinite transform or invalid viewport.
         */
        @JvmStatic
        fun create(
            matrix: Matrix4,
            width: Float,
            height: Float,
            depthRange: ClipDepthRange = ClipDepthRange.NEGATIVE_ONE_TO_ONE,
            reversedDepth: Boolean = false
        ): ScreenRayProjector? {
            if (!validDimension(width) || !validDimension(height)) return null
            val values = FloatArray(16)
            matrix.copyToColumns(values)
            if (values.any { !it.isFinite() }) return null
            val determinant = matrix.determinant
            if (!determinant.isFinite() || determinant == 0f) return null

            val minimum = if (depthRange == ClipDepthRange.ZERO_TO_ONE) 0f else -1f
            val near = if (reversedDepth) 1f else minimum
            val middle = (minimum + 1f) * 0.5f
            val inverse = matrix.inverted()
            inverse.copyToColumns(values)
            if (values.any { !it.isFinite() }) return null
            return ScreenRayProjector(inverse, width, height, near, middle)
        }

        private fun validDimension(value: Float): Boolean = value.isFinite() && value > 0f

        private fun Vector4F.worldPoint(): Vector3F? {
            if (!w.isFinite() || w == 0f) return null
            val point = Vector3F(x / w, y / w, z / w)
            return if (point.x.isFinite() && point.y.isFinite() && point.z.isFinite()) point else null
        }
    }
}
