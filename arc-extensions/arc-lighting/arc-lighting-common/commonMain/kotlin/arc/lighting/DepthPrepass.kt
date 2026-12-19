package arc.lighting

import arc.graphics.BlendState
import arc.graphics.DepthState
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.vertex.Mesh
import arc.renderer.program
import korlibs.math.geom.Matrix4

/**
 * Draw opaque geometry into a borrowed target.
 */
class DepthPrepass(private val context: RenderContext, embedded: Boolean = false) : AutoCloseable {

    private val shader = program(DEPTH_VERTEX, DEPTH_FRAGMENT, embedded)

    fun render(target: RenderTarget, camera: Matrix4, block: DepthPrepass.() -> Unit) {
        require(target.depthStencil)
        context.beginScopedPass(emptySet()).use {
            context.bindTarget(target)
            context.setViewport(0, 0, target.width, target.height)
            context.setDepth(DepthState(true, true))
            context.setBlend(BlendState.DISABLED)
            context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            shader.bind()
            shader.setUniform("camera", camera)
            block()
            shader.unbind()
        }
    }

    fun draw(mesh: Mesh, model: Matrix4) {
        shader.setUniform("model", model)
        context.drawer.draw(mesh)
    }

    override fun close() = shader.cleanup()
}

private const val DEPTH_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    uniform mat4 model;
    uniform mat4 camera;

    void main() {
        gl_Position = camera * (model * vec4(position, 1.0));
    }
"""

private const val DEPTH_FRAGMENT = """
    #version 410
    out vec4 result;

    void main() {
        result = vec4(0.0);
    }
"""
