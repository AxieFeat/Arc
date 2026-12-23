package arc.raytracing.d3d12

import arc.d3d.D3dAccess
import arc.graphics.GraphicsDevice
import arc.raytracing.RayTracingDevice

/**
 * Opens the Direct3D 12 ray-tracing extension. The caller owns the returned device.
 * Ray dispatches bind up to 32 raw 32-bit words at `b0`; omitted words are zero on every dispatch.
 * Inline query compute shaders must use `[numthreads(8, 8, 1)]` and ignore invocations outside the output image.
 * Ray-generation pipelines launch one invocation per output pixel instead.
 *
 * @return Ray-tracing device for this graphics device.
 * @throws IllegalArgumentException If acceleration structures are unavailable or disabled.
 */
fun GraphicsDevice.dxr(): RayTracingDevice {
    require(capabilities.accelerationStructures) { "DXR is unavailable or disabled" }
    return DxrDevice(D3dAccess(this, 1), capabilities.rayQuery, capabilities.rayPipeline)
}
