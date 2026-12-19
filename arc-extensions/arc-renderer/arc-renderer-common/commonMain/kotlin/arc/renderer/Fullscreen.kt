package arc.renderer

import arc.asset.asRuntimeAsset
import arc.graphics.DrawerMode
import arc.graphics.RenderContext
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance
import arc.texture.Texture

fun program(vertex: String, fragment: String, embedded: Boolean): ShaderInstance {
    val shader = ShaderInstance.of(source(embedded, vertex), source(embedded, fragment))
    try {
        shader.compileShaders()
        return shader
    } catch (failure: Throwable) {
        shader.cleanup()
        throw failure
    }
}

private fun source(embedded: Boolean, code: String) = code.trimIndent().let {
    if (embedded) it.replace("#version 410", "#version 300 es\nprecision highp float;\nprecision highp int;") else it
}.asRuntimeAsset()

/**
 * Draw a single oversized triangle. The caller owns the target and viewport.
 */
class Fullscreen(private val context: RenderContext, private val embedded: Boolean = false) : AutoCloseable {

    private val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    private val triangle = context.drawer.begin(DrawerMode.TRIANGLES, format).use {
        it.addVertex(-1f, -1f, 0f)
        it.addVertex(3f, -1f, 0f)
        it.addVertex(-1f, 3f, 0f)
        it.buildArray()
    }
    private val nearest = context.device.createSampler(TextureSampling.NEAREST)
    private val programs = mutableMapOf<String, ShaderInstance>()

    fun draw(fragment: String, vararg textures: Texture, uniforms: ShaderInstance.() -> Unit = {}) {
        drawTextures(fragment, textures, uniforms)
    }

    fun drawTextures(fragment: String, textures: Array<out Texture>, uniforms: ShaderInstance.() -> Unit) {
        val shader = programs.getOrPut(fragment) { program(VERTEX, fragment, embedded) }
        context.beginScopedPass(textures.indices.toSet()).use {
            context.disableCull()
            context.disableDepthTest()
            context.disableBlend()
            shader.bind()
            textures.forEachIndexed { index, texture ->
                shader.setUniform("source$index", index)
                context.bindTexture(texture, index)
                context.bindSampler(nearest, index)
            }
            shader.uniforms()
            context.drawer.draw(triangle)
            shader.unbind()
        }
    }

    override fun close() {
        programs.values.forEach { it.cleanup() }
        programs.clear()
        nearest.cleanup()
        triangle.cleanup()
    }

    companion object {

        private const val VERTEX = """
            #version 410
            layout(location = 0) in vec3 position;
            out vec2 uv;

            void main() {
                uv = position.xy * 0.5 + 0.5;
                gl_Position = vec4(position, 1.0);
            }
        """

        const val COPY = """
            #version 410
            uniform sampler2D source0;
            in vec2 uv;
            out vec4 result;

            void main() {
                result = texture(source0, uv);
            }
        """
    }
}
