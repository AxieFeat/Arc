package arc.display

import arc.Application
import arc.graphics.DrawerMode
import arc.graphics.EmptyShaderInstance
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.input.mouse.VirtualMouseInput
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import korlibs.math.geom.Matrix4

/**
 * A textured 20-by-10 display surface shared by render backends.
 * The display owns its framebuffer and geometry. Close it once on the render thread.
 *
 * @param width Positive framebuffer width in pixels.
 * @param height Positive framebuffer height in pixels.
 */
class SimpleDisplay(
    override val width: Int,
    override val height: Int
) : Display {

    init {
        require(width > 0 && height > 0) { "Display dimensions must be positive" }
    }

    private val context = Application.find().renderContext

    override var matrix: Matrix4 = Matrix4()

    override val mouse: VirtualMouseInput = VirtualMouseInput.of(this)

    private val surface = DisplaySurface.create(FrameBuffer.create(width, height, useDepth = true)) {
        val format = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.UV)
            .build()
        context.drawer.begin(DrawerMode.TRIANGLES, format, DISPLAY_VERTEX_WORDS)
    }

    override fun render(shader: ShaderInstance) {
        surface.requireOpen()
        context.beginScopedPass(DISPLAY_TEXTURE_UNITS).use {
            if (shader !== EmptyShaderInstance) context.bindShader(shader)

            surface.target.bindTexture()
            context.drawer.draw(matrix, surface.geometry)
        }
    }

    override fun clear() {
        surface.requireOpen()
        context.beginScopedPass(emptySet()).use {
            surface.target.bind(true)
            surface.target.clear()
        }
    }

    override fun bind() {
        surface.requireOpen()
        surface.target.bind(true)
    }

    override fun unbind() {
        surface.requireOpen()
        surface.target.unbind()
    }

    override fun cleanup() {
        surface.close()
    }

    internal object Factory : Display.Factory {

        override fun create(width: Int, height: Int): Display {
            return SimpleDisplay(width, height)
        }
    }
}

private val DISPLAY_TEXTURE_UNITS = setOf(0)
