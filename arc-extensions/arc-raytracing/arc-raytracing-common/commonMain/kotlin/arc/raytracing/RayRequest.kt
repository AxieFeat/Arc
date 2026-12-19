package arc.raytracing

import arc.graphics.FeaturePolicy
import arc.graphics.RenderCapabilities

data class RayRequest(
    val mode: RayMode,
    val policy: FeaturePolicy = FeaturePolicy.AUTO,
    val budget: Long = DEFAULT_BYTES
) {

    init {
        require(budget >= 0)
    }

    /**
     * Count output and history separately from the geometry cache.
     *
     * @param device Capabilities used to select the ray tracing path.
     * @param width Width in pixels.
     * @param height Height in pixels.
     *
     * @return Rendering plan compatible with the supplied capabilities and resolution.
     */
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
