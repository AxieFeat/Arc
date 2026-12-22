package arc.gltest

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GeometryDraw
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** An actual fullscreen triangle; consecutive instance records are opaque red and green. */
internal class VertexArrayScene(val count: Int = 2) : AutoCloseable {

    private val shader = NativeShader(
        shaderProfile + "layout(location=0) in vec3 p; layout(location=1) in vec4 tint; out vec4 paint;" +
                "void main() { gl_Position = vec4(p,1.0); paint = vec4(tint.rg, float(gl_InstanceID & 1), 1.0); }",
        shaderProfile + "in vec4 paint; out vec4 color; void main() { color = paint; }",
        testShaderSettings,
    )
    val device = NativeContext.device
    private val positions = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    private val color = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
    private val vertexBytes = direct(VERTEX_BYTES).apply {
        asFloatBuffer().put(floatArrayOf(-1f, -1f, 0f, 3f, -1f, 0f, -1f, 3f, 0f))
    }
    private val vertexBuffer = buffer(BufferUsage.VERTEX, vertexBytes)
    private val colors = buffer(BufferUsage.VERTEX, direct(count * color.nextOffset).apply {
        repeat(count) { index ->
            put(if (index % 2 == 0) -1 else 0)
            put(if (index % 2 == 0) 0 else -1)
            put(0)
            put(-1)
        }
        flip()
    })
    private val indices = buffer(BufferUsage.INDEX, direct(3 * Short.SIZE_BYTES).apply {
        asShortBuffer().put(shortArrayOf(0, 1, 2))
    })
    private val instance = InstanceBuffer.view(BufferRange(colors), color, count)
    private val vertices = VertexBufferView(BufferRange(vertexBuffer), positions, vertices = 3)
    private val section = MeshSection(0, 3)
    private val triangle = Mesh(vertices)
    private val indexed = Mesh(vertices, IndexBuffer(BufferRange(indices), IndexType.UINT16, 3))

    init {
        instance.publish(count)
        shader.compileShaders()
        shader.bind()
        NativeGl.glViewport(0, 0, 8, 8)
    }

    fun command(firstInstance: Int, withIndex: Boolean = false): GeometryDraw {
        val mesh = if (withIndex) indexed else triangle
        return GeometryDraw(mesh, section, instance, 1, firstInstance).also { it.validate(device) }
    }

    fun submit(firstInstance: Int, withIndex: Boolean = false) {
        val mesh = if (withIndex) indexed else triangle
        NativeContext.drawer.draw(mesh, section, instance, 1, firstInstance)
    }

    fun submitRange(offset: Int, first: Int = 0, amount: Int = 1, withIndex: Boolean = false) {
        val records = first + amount
        val stride = color.nextOffset.toLong()
        InstanceBuffer.view(BufferRange(colors, offset * stride, records * stride), color, records).use { view ->
            view.publish(records)
            NativeContext.drawer.draw(if (withIndex) indexed else triangle, section, view, amount, first)
        }
    }

    fun assertPixel(red: Int, green: Int, blue: Int = 0) {
        val pixel = direct(4)
        NativeGl.glReadPixels(4, 4, 1, 1, NativeGl.GL_RGBA, NativeGl.GL_UNSIGNED_BYTE, pixel)
        assertEquals(red, pixel.get(0).toUByte().toInt())
        assertEquals(green, pixel.get(1).toUByte().toInt())
        assertEquals(blue, pixel.get(2).toUByte().toInt())
    }

    fun releaseIndices() {
        indices.cleanup()
    }

    override fun close() {
        instance.cleanup()
        vertices.cleanup()
        indices.cleanup()
        colors.cleanup()
        vertexBuffer.cleanup()
        shader.cleanup()
        NativeContext.releaseDevice()
    }

    private fun direct(size: Int) = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())

    fun buffer(usage: BufferUsage, bytes: ByteBuffer): GraphicsBuffer {
        val buffer = device.createBuffer(BufferDescription(bytes.remaining().toLong(), setOf(usage), MemoryUsage.STATIC))
        buffer.write(DirectJvmBuffer(bytes))
        return buffer
    }

    private companion object {

        const val VERTEX_BYTES = 3 * 3 * Float.SIZE_BYTES
    }
}
