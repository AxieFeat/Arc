package arc.lighting

import arc.DriverLifetime
import arc.graphics.RenderContext
import arc.graphics.vertex.Mesh
import arc.shader.ShaderInstance
import korlibs.math.geom.Matrix4

internal class Surfaces(private val context: RenderContext) : AutoCloseable {

    private val lifetime = DriverLifetime()
    private val white = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(-1, -1, -1, -1)) }
    private val flat = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(-128, -128, -1, -1)) }

    fun draw(shader: ShaderInstance, mesh: Mesh, surface: PbrMaterial, model: Matrix4) {
        context.bindTexture(surface.normal ?: flat)
        context.bindTexture(surface.texture ?: white, 1)
        shader.setUniform("emissive", surface.emissive)
        shader.setUniform("occlusion", surface.occlusion)
        shader.setUniform("model", model)
        shader.setUniform("albedo", surface.albedo)
        shader.setUniform("roughness", surface.roughness)
        shader.setUniform("metallic", surface.metallic)
        context.drawer.draw(mesh)
    }

    override fun close() {
        lifetime.close()
    }
}
