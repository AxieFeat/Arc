package arc.vk

import arc.Application
import arc.asset.asRuntimeAsset
import arc.graphics.ColorWriteMask
import arc.graphics.DrawBuffer
import arc.graphics.DrawerMode
import arc.graphics.PixelRect
import arc.graphics.RenderContext
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import arc.shader.UniformBuffer
import arc.texture.TextureAtlas

@Suppress("MagicNumber") // Offsets and colors are part of the expected test image.
internal object VulkanDrawChecks {

    const val VERTEX = """
        #version 410
        layout(location = 0) in vec3 position;
        uniform mat4 modelMatrix;
        void main() { gl_Position = modelMatrix * vec4(position, 1.0); }
    """

    const val TEXTURED = """
        #version 410
        uniform sampler2D image;
        uniform sampler2D overlay;
        uniform Colors { vec4 tint; };
        uniform float intensity;
        out vec4 color;
        void main() {
            color = texture(image, vec2(0.5)) * tint * intensity;
            color.r -= texture(overlay, vec2(0.5)).r;
        }
    """

    const val BLIT_VERTEX = """
        in vec3 position;
        in vec2 uv;
        out vec2 coord;
        void main() { coord = uv; gl_Position = vec4(position, 1.0); }
    """

    const val BLIT_FRAGMENT = """
        in vec2 coord;
        uniform sampler2D image;
        out vec4 color;
        void main() { color = texture(image, coord); }
    """

    fun renderFrames(application: Application) {
        val context = application.renderContext
        val shader = compile(VERTEX, TEXTURED)
        val blit = compile(BLIT_VERTEX, BLIT_FRAGMENT)
        val ubo = UniformBuffer.of(16)
        ubo.update { repeat(4) { writeFloat(1f) } }
        shader.uploadUniformBuffer("Colors", ubo)
        val texture = TextureAtlas.raw(byteArrayOf(-1, -1, -1, -1), 1, 1)
        val overlay = context.createRgbaTexture(1, 1, byteArrayOf(0, -1, 0, -1))
        val sampler = context.createSampler(TextureSampling.NEAREST)
        val target = FrameBuffer.create(32, 32, true)

        repeat(6) { index ->
            if (index == 2) {
                application.window.isVsync = false
                application.window.resize(360, 240)
                target.resize(64, 64)
            }
            context.beginFrame()
            context.clearTarget(0f, 0f, 0f, 1f, depth = true, stencil = true)
            context.beginScopedPass().use {
                target.bind(true)
                context.clearTarget(1f, 0f, 0f, 1f, depth = true, stencil = true)
                context.setScissor(PixelRect(0, 0, target.width, target.height / 2))
                context.setColorWrite(ColorWriteMask(red = false))
                context.clearTarget(0f, 1f, 0f, 1f)
                context.setColorWrite(ColorWriteMask.ALL)
                context.setScissor(null)
                shader.bind()
                context.bindTexture(texture)
                context.bindTexture(overlay, 1)
                context.bindSampler(sampler, 1)
                shader.setUniform("overlay", 1)
                shader.setUniform("intensity", 1f)
                context.enableCull()
                drawTriangle(context)
                target.unbind()
            }

            blit.bind()
            target.render(application.window.width, application.window.height)
            context.endFrame()
        }

        target.cleanup()
        sampler.cleanup()
        texture.cleanup()
        overlay.cleanup()
        ubo.cleanup()
        blit.cleanup()
        shader.cleanup()
    }

    fun drawTriangle(context: RenderContext) {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        DrawBuffer.of(DrawerMode.TRIANGLES, format).use { vertices ->
            vertices.addVertex(-0.75f, -0.75f, -0.5f)
            vertices.addVertex(0.75f, -0.75f, -0.5f)
            vertices.addVertex(0f, 0.75f, -0.5f)
            vertices.buildArray().use { buffer ->
                context.drawer.draw(buffer)
                buffer.write(vertices.byteBuffer, 3)
            }
        }
    }

    fun fullscreenTriangle(): VertexArrayBuffer {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        return DrawBuffer.of(DrawerMode.TRIANGLES, format).use { vertices ->
            vertices.addVertex(-1f, -1f, 0f)
            vertices.addVertex(3f, -1f, 0f)
            vertices.addVertex(-1f, 3f, 0f)
            vertices.buildArray()
        }
    }

    fun compile(vertex: String, fragment: String): ShaderInstance {
        return ShaderInstance.of(vertex.trimIndent().asRuntimeAsset(), fragment.trimIndent().asRuntimeAsset()).also {
            it.compileShaders()
        }
    }
}
