package arc.lighting

import arc.graphics.FeaturePolicy
import arc.graphics.RenderCapabilities

internal const val TILE = 16

internal const val HEADER = 2

internal const val GBUFFER_BYTES = 28

internal fun tiles(pixels: Int) = (pixels - 1) / TILE + 1

@Suppress("MagicNumber") // Byte counts follow the light and tile buffer layouts.
fun LightingRequest.select(device: RenderCapabilities, width: Int, height: Int, lights: Int): LightingPlan {
    require(width > 0 && height > 0 && lights >= 0)
    val forward = LightingTechnique.FORWARD
    if (policy == FeaturePolicy.DISABLED || technique == forward) return LightingPlan(forward, 0, "Forward selected")

    val automatic = technique == LightingTechnique.AUTO
    if (automatic && lights <= 32) return LightingPlan(forward, 0, "Small light list")
    val candidate = if (automatic) LightingTechnique.CLUSTERED else technique
    val plan = evaluate(candidate, device, width, height, lights)
    if (plan.technique != forward) return plan
    if (automatic) {
        val tiled = evaluate(LightingTechnique.FORWARD_PLUS, device, width, height, lights)
        if (tiled.technique != forward) return tiled
    }
    require(policy != FeaturePolicy.REQUIRED) { "$candidate: ${plan.reason}" }
    return plan
}

private fun LightingRequest.evaluate(
    candidate: LightingTechnique,
    device: RenderCapabilities,
    width: Int,
    height: Int,
    lights: Int
): LightingPlan {
    if (maxOf(width, height) > (device.maxTextureDimension ?: Int.MAX_VALUE)) return fallback("Target exceeds device limits")
    if (!device.textures.depthSampling) return fallback("Depth sampling unavailable")
    val pixels = width.toLong() * height
    if (candidate == LightingTechnique.DEFERRED) return deferred(device, pixels)

    if (!device.compute || device.maxStorageBuffers < 2) return fallback("Compute and two storage blocks required")
    val depth = if (candidate == LightingTechnique.CLUSTERED) slices else 1
    val cells = tiles(width).toLong() * tiles(height) * depth
    val stride = (capacity + HEADER) * Int.SIZE_BYTES
    val records = maxOf(1, lights).toLong() * ForwardLights.STRIDE
    val limit = minOf(device.maxStorageBufferRange, device.geometry.maxBufferSize, Int.MAX_VALUE.toLong())
    if (cells > limit / stride || records > limit) return fallback("Storage range exceeded")
    val lists = cells * stride + records
    if (lists > budget || pixels > (budget - lists) / 8) return fallback("Light lists and depth prepass exceed budget")
    return LightingPlan(candidate, lists + pixels * 8, "$depth depth slices, $capacity indices per cell")
}

private fun fallback(reason: String) = LightingPlan(LightingTechnique.FORWARD, 0, reason)

private fun LightingRequest.deferred(device: RenderCapabilities, pixels: Long): LightingPlan {
    if (!device.textures.hdr || device.textures.maxColors < 3 || device.maxTextureUnits < 4) return fallback("Requires three HDR outputs")
    if (pixels > budget / GBUFFER_BYTES) return fallback("G-buffer exceeds budget")
    return LightingPlan(LightingTechnique.DEFERRED, pixels * GBUFFER_BYTES, "Three RGBA16F outputs and depth")
}
