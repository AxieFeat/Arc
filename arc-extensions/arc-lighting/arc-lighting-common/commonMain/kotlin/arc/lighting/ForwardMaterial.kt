package arc.lighting

import arc.DriverLifetime
import arc.graphics.RenderContext
import arc.graphics.vertex.Mesh
import arc.renderer.program
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

class ForwardMaterial(
    private val context: RenderContext,
    embedded: Boolean = false,
    lightBudget: Int = context.device.capabilities.maxUniformBlockSize
) : AutoCloseable {

    private val lifetime = DriverLifetime()
    private val limit = minOf(context.device.capabilities.maxUniformBlockSize, lightBudget) / ForwardLights.STRIDE
    private val records = limit.coerceIn(1, if (embedded) EMBEDDED_LIGHTS else DESKTOP_LIGHTS)
    private val shader = lifetime.acquire { program(SURFACE_VERTEX, forwardFragment(records), embedded) }
    val lights = lifetime.acquire { ForwardLights(context.device, shader, lightBudget) }
    private val surfaces = lifetime.acquire { Surfaces(context) }

    fun render(scene: Lighting, camera: Matrix4, eye: Vector3F, block: ForwardMaterial.() -> Unit) {
        context.beginScopedPass(setOf(0, 1)).use {
            context.enableDepthTest()
            shader.bind()
            lights.upload(scene)
            shader.setUniform("camera", camera)
            shader.setUniform("eye", eye)
            shader.setUniform("normalMap", 0)
            shader.setUniform("baseMap", 1)
            block()
            shader.unbind()
        }
    }

    fun draw(mesh: Mesh, surface: PbrMaterial, model: Matrix4, opacity: Float = 1f) {
        context.setOpacity(shader, opacity)
        surfaces.draw(shader, mesh, surface, model)
    }

    override fun close() {
        lifetime.close()
    }

    companion object {

        private const val EMBEDDED_LIGHTS = 32
        private const val DESKTOP_LIGHTS = 256
    }
}
