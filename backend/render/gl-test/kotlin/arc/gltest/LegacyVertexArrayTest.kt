package arc.gltest

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexType
import arc.graphics.vertex.VertexUsage
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.ByteBuffer
import java.nio.ByteOrder

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class LegacyVertexArrayTest {

    @Test
    fun uploadsFrozenLayoutAndPixels() = withPassContext {
        val host = NativeGl.glGenVertexArrays()
        val hostBuffer = NativeGl.glGenBuffers()
        val element = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindVertexArray(host)
            NativeGl.glBindBuffer(NativeGl.GL_ARRAY_BUFFER, hostBuffer)
            NativeGl.glBindBuffer(NativeGl.GL_ELEMENT_ARRAY_BUFFER, element)
            val layout = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.COLOR).build()
            val reads = mutableListOf<Int>()
            val custom = object : VertexFormat by layout {
                override fun getOffset(index: Int): Int {
                    reads.add(NativeGl.glGetInteger(NativeGl.GL_VERTEX_ARRAY_BINDING))
                    return layout.getOffset(index)
                }
            }
            val bytes = triangle()
            val source = DirectJvmBuffer(bytes)
            LegacyArray(DrawerMode.TRIANGLES, custom, source, 3).use { array ->
                assertEquals(listOf(host, host), reads)
                assertEquals(host, NativeGl.glGetInteger(NativeGl.GL_VERTEX_ARRAY_BINDING))
                assertEquals(hostBuffer, NativeGl.glGetInteger(NativeGl.GL_ARRAY_BUFFER_BINDING))
                assertEquals(element, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
                layout.clear()
                assertEquals(STRIDE, array.format.nextOffset)
                assertThrows(UnsupportedOperationException::class.java) { array.format.clear() }
                array.write(source, 3)
                assertEquals(4, bytes.position())
                assertEquals(4 + 3 * STRIDE, bytes.limit())
                array.bind()
                assertEquals(array.data.id, attribute(0, NativeGl.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING))
                assertEquals(NativeGl.GL_UNSIGNED_BYTE, attribute(1, NativeGl.GL_VERTEX_ATTRIB_ARRAY_TYPE))
                assertEquals(1, attribute(1, NativeGl.GL_VERTEX_ATTRIB_ARRAY_NORMALIZED))
                assertEquals(STRIDE, attribute(1, NativeGl.GL_VERTEX_ATTRIB_ARRAY_STRIDE))
                drawRedTriangle()
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteBuffers(element)
            NativeGl.glDeleteBuffers(hostBuffer)
            NativeGl.glDeleteVertexArrays(host)
        }
    }

    @Test
    fun invalidFormatRestoresHost() = withPassContext {
        val host = NativeGl.glGenVertexArrays()
        val stream = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindVertexArray(host)
            NativeGl.glBindBuffer(NativeGl.GL_ARRAY_BUFFER, stream)
            val invalid = VertexFormatElement.of("invalid", 0, VertexType.FLOAT, VertexUsage.GENERIC, INVALID_COMPONENTS)
            val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(invalid).build()
            val source = DirectJvmBuffer(ByteBuffer.allocateDirect(format.nextOffset))
            assertThrows(IllegalArgumentException::class.java) { LegacyArray(DrawerMode.TRIANGLES, format, source, 1) }
            assertEquals(host, NativeGl.glGetInteger(NativeGl.GL_VERTEX_ARRAY_BINDING))
            assertEquals(stream, NativeGl.glGetInteger(NativeGl.GL_ARRAY_BUFFER_BINDING))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteBuffers(stream)
            NativeGl.glDeleteVertexArrays(host)
        }
    }

    private fun triangle(): ByteBuffer {
        val bytes = ByteBuffer.allocateDirect(8 + 3 * STRIDE).order(ByteOrder.nativeOrder())
        bytes.putInt(0)
        for ((x, y) in listOf(-1f to -1f, 3f to -1f, -1f to 3f)) {
            bytes.putFloat(x).putFloat(y).putFloat(0f)
            bytes.put(-1).put(0).put(0).put(-1)
        }
        val end = bytes.position()
        bytes.putInt(0).flip().position(4).limit(end)
        return bytes
    }

    private fun attribute(location: Int, parameter: Int): Int {
        val value = IntArray(4)
        NativeGl.glGetVertexAttribiv(location, parameter, value)
        return value[0]
    }

    private fun drawRedTriangle() {
        val shader = NativeShader(
            shaderProfile + "layout(location=0) in vec3 p; layout(location=1) in vec4 c; out vec4 paint;" +
                    "void main() { gl_Position = vec4(p,1.0); paint = c; }",
            shaderProfile + "in vec4 paint; out vec4 color; void main() { color = paint; }",
            testShaderSettings,
        )
        try {
            shader.compileShaders()
            shader.bind()
            NativeGl.glViewport(0, 0, 8, 8)
            NativeGl.glDrawArrays(NativeGl.GL_TRIANGLES, 0, 3)
            val pixel = ByteBuffer.allocateDirect(4)
            NativeGl.glReadPixels(4, 4, 1, 1, NativeGl.GL_RGBA, NativeGl.GL_UNSIGNED_BYTE, pixel)
            assertEquals(MAX_CHANNEL, pixel[0].toUByte().toInt())
            assertEquals(0, pixel[1].toInt())
            assertEquals(0, pixel[2].toInt())
        } finally {
            shader.cleanup()
        }
    }

    private companion object {

        const val MAX_CHANNEL = 255
        const val INVALID_COMPONENTS = 5
        const val STRIDE = 16
    }
}
