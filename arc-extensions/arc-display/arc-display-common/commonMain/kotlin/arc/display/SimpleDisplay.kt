package arc.display

import arc.Application
import arc.graphics.DrawerMode
import arc.graphics.EmptyShaderInstance
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.input.mouse.PLANE_HEIGHT
import arc.input.mouse.PLANE_WIDTH
import arc.input.mouse.VirtualMouseInput
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import korlibs.math.geom.Matrix4

/**
 * A textured display surface shared by render backends.
 */
class SimpleDisplay(
    override val width: Int,
    override val height: Int
) : Display {

    private val context = Application.find().renderContext

    override var matrix: Matrix4 = Matrix4()

    override val mouse: VirtualMouseInput = VirtualMouseInput.of(this)

    private val frameBuffer = FrameBuffer.create(
        width = width,
        height = height,
        useDepth = true
    )

    private val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .build()

    private val buffer = context.drawer.begin(DrawerMode.TRIANGLES, format, 256).use { buffer ->
        val minX = 0f
        val minY = 0f
        val maxX = PLANE_WIDTH
        val maxY = PLANE_HEIGHT
        val z = 0f

        buffer.addVertex(minX, maxY, z).setTexture(0f, 1f) // top-left
        buffer.addVertex(minX, minY, z).setTexture(0f, 0f) // bottom-left
        buffer.addVertex(maxX, minY, z).setTexture(1f, 0f) // bottom-right

        buffer.addVertex(minX, maxY, z).setTexture(0f, 1f) // top-left
        buffer.addVertex(maxX, minY, z).setTexture(1f, 0f) // bottom-right
        buffer.addVertex(maxX, maxY, z).setTexture(1f, 1f) // top-right

        return@use buffer.build()
    }

    override fun render(shader: ShaderInstance) {
        context.beginScopedPass(setOf(0)).use {
            if (shader !== EmptyShaderInstance) context.bindShader(shader)

            frameBuffer.bindTexture()
            context.drawer.draw(matrix, buffer)
        }
    }

    override fun clear() {
        context.beginScopedPass(emptySet()).use {
            bind()
            frameBuffer.clear()
        }
    }

    override fun bind() {
        frameBuffer.bind(true)
    }

    override fun unbind() {
        frameBuffer.unbind()
    }

    override fun cleanup() {
        buffer.cleanup()
        frameBuffer.cleanup()
    }

    internal object Factory : Display.Factory {

        override fun create(width: Int, height: Int): Display {
            return SimpleDisplay(width, height)
        }
    }
}
