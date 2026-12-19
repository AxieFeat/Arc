package arc.samples

import arc.d3d.Direct3DContext
import arc.graphics.StorageImage
import arc.graphics.TextureSampling
import arc.raytracing.RayTracingDevice
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.d3d12.dxr
import arc.raytracing.vk.createHybridQuery
import arc.raytracing.vk.createRoomTracer
import arc.raytracing.vk.vulkanRayTracing
import arc.renderer.Fullscreen

internal fun GeometrySample.rayDevice() = own(if (context is Direct3DContext) device.dxr() else device.vulkanRayTracing())

internal fun GeometrySample.querySource(glsl: String) = if (context is Direct3DContext) "/direct/shadow.query.cs.dxil" else glsl

internal fun GeometrySample.hybridQuery(device: RayTracingDevice) = if (context is Direct3DContext) {
    device.createQuery("/direct/hybrid.query.cs.dxil")
} else {
    device.createHybridQuery()
}

internal fun GeometrySample.roomTracer(device: RayTracingDevice) = if (context is Direct3DContext) {
    device.createPipeline(RayTracingPipelineDescription("/direct/room.rt.lib.dxil#generate", "miss", "closest", "cutout"))
} else {
    device.createRoomTracer()
}

internal fun GeometrySample.rayScreen(): (StorageImage) -> Unit {
    val graphics = context
    if (graphics !is Direct3DContext) {
        val screen = own(Fullscreen(graphics, embedded))
        return { screen.draw(Fullscreen.COPY, it) }
    }

    val triangle = screenTriangle()
    val sampler = own(device.createSampler(TextureSampling.NEAREST))
    val copy = own(graphics.program(GeometrySample::class.java, "/direct/overlay", emptyMap()))
    copy.compileShaders()
    return { texture ->
        graphics.beginScopedPass().use {
            copy.bind()
            graphics.bindTexture(texture)
            graphics.bindSampler(sampler)
            graphics.drawer.draw(triangle)
        }
    }
}
