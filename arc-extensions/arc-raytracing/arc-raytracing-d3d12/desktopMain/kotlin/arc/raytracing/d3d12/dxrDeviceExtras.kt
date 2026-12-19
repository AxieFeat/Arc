package arc.raytracing.d3d12

import arc.d3d.D3dAccess
import arc.graphics.GraphicsDevice
import arc.raytracing.RayTracingDevice

fun GraphicsDevice.dxr(): RayTracingDevice {
    require(capabilities.accelerationStructures) { "DXR is unavailable or disabled" }
    return DxrDevice(D3dAccess(this, 1), capabilities.rayQuery, capabilities.rayPipeline)
}
