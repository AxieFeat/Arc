package arc.raytracing

import arc.graphics.FeaturePolicy
import arc.graphics.RenderCapabilities

enum class RayMode {

    RASTER,
    QUERY,
    PIPELINE
}

data class RayPlan(val mode: RayMode, val bytes: Long, val reason: String)

private const val DEFAULT_BYTES = 64L * 1024 * 1024

data class RayRequest(
    val mode: RayMode,
    val policy: FeaturePolicy = FeaturePolicy.AUTO,
    val budget: Long = DEFAULT_BYTES
) {

    init {
        require(budget >= 0)
    }

    /** Count output and history separately from the geometry cache. */
    fun select(device: RenderCapabilities, width: Int, height: Int): RayPlan {
        require(width > 0 && height > 0)
        val pixels = width.toLong() * height
        val stride = if (mode == RayMode.QUERY) QUERY_BYTES else PIPELINE_BYTES
        val unavailable = when {
            mode == RayMode.RASTER || policy == FeaturePolicy.DISABLED -> return RayPlan(RayMode.RASTER, 0, "Disabled")
            mode == RayMode.QUERY && !device.rayQuery -> "Ray query unavailable"
            mode == RayMode.PIPELINE && !device.rayPipeline -> "Ray tracing pipeline unavailable"
            maxOf(width, height) > (device.maxTextureDimension ?: Int.MAX_VALUE) -> "History exceeds texture dimensions"
            pixels > budget / stride -> "History exceeds budget"
            pixels > device.maxStorageBufferRange / (stride - Int.SIZE_BYTES) -> "History exceeds storage range"
            else -> return RayPlan(mode, pixels * stride, "Available")
        }
        require(policy != FeaturePolicy.REQUIRED) { unavailable }
        return RayPlan(RayMode.RASTER, 0, unavailable)
    }

    companion object {

        private const val QUERY_BYTES = 68
        private const val PIPELINE_BYTES = 20
    }
}

/** History belongs to one camera. Only submitted frames advance the sequence. */
class RayHistory {

    data class Key(val generation: Long, val width: Int, val height: Int, val revision: Long, val scale: Float = 1f)

    private var previous: Key? = null
    var samples = 0
        private set
    var frames = 0
        private set

    fun begin(key: Key, cut: Boolean = false): Int {
        require(key.width > 0 && key.height > 0 && key.scale > 0f)
        if (previous != key || cut) {
            samples = 0
            frames = 0
            previous = key
        }
        return samples
    }

    fun commit(samplesPerPixel: Int) {
        check(previous != null)
        require(samplesPerPixel in 1..Int.MAX_VALUE - samples)
        samples += samplesPerPixel
        frames++
    }
}
