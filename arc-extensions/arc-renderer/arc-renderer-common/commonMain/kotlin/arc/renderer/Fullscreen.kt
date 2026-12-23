package arc.renderer

import arc.DriverLifetime
import arc.asset.asRuntimeAsset
import arc.graphics.DrawerMode
import arc.graphics.RenderContext
import arc.graphics.TextureSampling
import arc.graphics.buildArrayAndClose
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
        runCatching { shader.cleanup() }.exceptionOrNull()?.let { failure.addSuppressed(it) }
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

    private val lifetime = DriverLifetime()
    private val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    private val triangle = lifetime.acquire {
        context.drawer.begin(DrawerMode.TRIANGLES, format, TRIANGLE_WORDS).buildArrayAndClose {
            addVertex(-1f, -1f, 0f)
            addVertex(3f, -1f, 0f)
            addVertex(-1f, 3f, 0f)
        }
    }
    private val nearest = lifetime.acquire { context.device.createSampler(TextureSampling.NEAREST) }
    private val programs = mutableMapOf<String, ShaderInstance>()
    private var closed = false

    fun draw(fragment: String, vararg textures: Texture, uniforms: ShaderInstance.() -> Unit = {}) {
        drawTextures(fragment, textures, uniforms)
    }

    fun drawTextures(fragment: String, textures: Array<out Texture>, uniforms: ShaderInstance.() -> Unit) {
        check(!closed) { "Fullscreen renderer is closed" }
        val shader = programs.getOrPut(fragment) {
            program(VERTEX, fragment, embedded).also { lifetime.defer(it::close) }
        }
        context.beginScopedPass(fullscreenTextureUnits(textures.size)).use {
            context.disableCull()
            context.disableDepthTest()
            context.disableBlend()
            shader.bind()
            textures.forEachIndexed { index, texture ->
                shader.setUniform(fullscreenSourceUniform(index), index)
                context.bindTexture(texture, index)
                context.bindSampler(nearest, index)
            }
            shader.uniforms()
            context.drawer.draw(triangle)
            shader.unbind()
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        programs.clear()
        lifetime.close()
    }

    companion object {

        private const val TRIANGLE_WORDS = 9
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
