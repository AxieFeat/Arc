package arc.samples

import korlibs.math.geom.Vector3F
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analytic unit box. No triangles, instance transforms or acceleration structures are shared with the GPU.
 */
@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class RoomReference(private val seed: Int) {

    private var state = 0

    private fun random(): Float {
        state = state * 747796405 + 2891336453u.toInt()
        val bits = ((state ushr ((state ushr 28) + 4)) xor state) * 277803737
        return (((bits ushr 22) xor bits) and 0xffffff) / 16777216f
    }

    private fun dot(a: Vector3F, b: Vector3F) = a.x * b.x + a.y * b.y + a.z * b.z

    private fun cross(a: Vector3F, b: Vector3F) = Vector3F(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )

    private fun exit(origin: Float, direction: Float): Float = when {
        direction > 0f -> (1f - origin) / direction
        direction < 0f -> (-1f - origin) / direction
        else -> Float.POSITIVE_INFINITY
    }

    private fun scatter(normal: Vector3F): Vector3F {
        val axis = if (normal.y == 0f) Vector3F(0f, 1f, 0f) else Vector3F(1f, 0f, 0f)
        val u = cross(normal, axis)
        val v = cross(normal, u)
        val angle = random() * 6.283185f
        val radius = sqrt(random())
        return (u * cos(angle) + v * sin(angle)) * radius + normal * sqrt(maxOf(0f, 1f - radius * radius))
    }

    private fun trace(pixel: Int, sample: Int, light: Float, indirect: Boolean): Vector3F {
        state = seed xor (pixel * 1664525 + sample * 1013904223)
        val x = (pixel % SIDE + random()) / SIDE * 2f - 1f
        val y = (pixel / SIDE + random()) / SIDE * 2f - 1f
        var ray = Vector3F(x, y, -0.85f).normalized()
        var point = Vector3F(0f, 0f, 0.94f)
        var color = Vector3F(0f, 0f, 0f)
        var weight = Vector3F(1f, 1f, 1f)
        repeat(4) { bounce ->
            val tx = exit(point.x, ray.x)
            val ty = exit(point.y, ray.y)
            val tz = exit(point.z, ray.z)
            val t = minOf(tx, ty, tz)
            // Near a box edge an outgoing ray can leave the room before the minimum hit distance.
            if (t < 0.0001f) return color
            val normal = when (t) {
                tx -> Vector3F(if (ray.x > 0f) -1f else 1f, 0f, 0f)
                ty -> Vector3F(0f, if (ray.y > 0f) -1f else 1f, 0f)
                else -> Vector3F(0f, 0f, if (ray.z > 0f) -1f else 1f)
            }
            point += ray * t + normal * 0.001f
            weight = when (normal.x) {
                1f -> Vector3F(weight.x * 0.85f, weight.y * 0.12f, weight.z * 0.06f)
                -1f -> Vector3F(weight.x * 0.06f, weight.y * 0.65f, weight.z * 0.1f)
                else -> weight * 0.73f
            }
            if (!indirect || bounce > 0) {
                // Both endpoints are inside a convex box. No wall can occlude this segment.
                val source = Vector3F(light + (random() - 0.5f) * 0.4f, 0.75f, -0.25f + (random() - 0.5f) * 0.4f)
                val toLight = source - point
                val cosine = maxOf(0f, dot(normal, toLight.normalized()))
                color += weight * (cosine / maxOf(0.02f, dot(toLight, toLight)))
            }
            ray = scatter(normal)
        }
        return color
    }

    /**
     * Compare raw linear sums before image quantization and tone mapping.
     *
     * @param data Readback of the accumulated linear radiance.
     * @param samples Sample count used by the operation.
     * @param light Light intensity used by the reference calculation.
     * @param indirect Whether the reference includes indirect illumination.
     *
     * @return Error between the accumulated radiance and the reference solution.
     */
    fun error(data: ByteArray, samples: Int, light: Float, indirect: Boolean): Float {
        require(data.size == SIDE * SIDE * STRIDE && samples > 0)
        var error = 0f
        for (y in PROBES) {
            for (x in PROBES) {
                val pixel = y * SIDE + x
                var expected = Vector3F(0f, 0f, 0f)
                repeat(samples) { expected += trace(pixel, it, light, indirect) }
                val offset = pixel * STRIDE
                check(Float.fromBits(data.intAt(offset + 12)) == samples.toFloat())
                val deviation = maxOf(
                    data.difference(offset, expected.x),
                    data.difference(offset + 4, expected.y),
                    data.difference(offset + 8, expected.z)
                ) / samples
                check(deviation < 0.002f) { "Secondary ray error $deviation at ($x, $y) for $samples samples" }
                error = maxOf(error, deviation)
            }
        }
        return error
    }

    private fun ByteArray.difference(offset: Int, sum: Float) = abs(Float.fromBits(intAt(offset)) - sum)

    companion object {

        const val SIDE = 128
        const val STRIDE = 16
        private val PROBES = intArrayOf(11, 33, 64, 86, 117)
    }
}
