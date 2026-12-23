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
                checkVertexStride(1, STRIDE)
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
    fun feedsMixedInputsAcrossPadding() = withPassContext {
        val format = VertexFormat.builder()
                .add(VertexFormatElement.POSITION)
                .add(VertexFormatElement.of("Pad", 0, VertexType.INT, VertexUsage.PADDING, 1))
                .add(VertexFormatElement.of("Light", 0, VertexType.SHORT, VertexUsage.GENERIC, 2))
                .add(VertexFormatElement.of("Pair", 0, VertexType.INT, VertexUsage.GENERIC, 2))
                .add(VertexFormatElement.of("Mask", 0, VertexType.UINT, VertexUsage.GENERIC, 1))
                .add(VertexFormatElement.COLOR)
                .build()
        val bytes = ByteBuffer.allocateDirect(format.nextOffset * 3).order(ByteOrder.nativeOrder())
        for ((x, y) in listOf(-1f to -1f, 3f to -1f, -1f to 3f)) {
            bytes.putFloat(x).putFloat(y).putFloat(0f).putInt(-1)
            bytes.putShort(-2).putShort(LIGHT).putInt(SIGNED).putInt(UNSIGNED)
            bytes.putInt(Int.MIN_VALUE).put(-1).put(0).put(0).put(-1)
        }
        bytes.flip()
        LegacyArray(DrawerMode.TRIANGLES, format, DirectJvmBuffer(bytes), 3).use { array ->
            array.bind()
            assertEquals(0, attribute(1, NativeGl.GL_VERTEX_ATTRIB_ARRAY_ENABLED))
            assertEquals(1, attribute(3, NativeGl.GL_VERTEX_ATTRIB_ARRAY_INTEGER))
            assertEquals(1, attribute(4, NativeGl.GL_VERTEX_ATTRIB_ARRAY_INTEGER))
            checkVertexStride(2, format.nextOffset)
            drawRedTriangle(MIXED_VERTEX_SHADER)
        }
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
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

    private fun drawRedTriangle(vertex: String = COLOR_VERTEX_SHADER) {
        val shader = NativeShader(
            shaderProfile + vertex,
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

        const val LIGHT: Short = 12
        const val SIGNED = -7
        const val UNSIGNED = 1_024
        const val COLOR_VERTEX_SHADER = "layout(location=0) in vec3 p; layout(location=1) in vec4 c; out vec4 paint;" +
                "void main() { gl_Position = vec4(p,1.0); paint = c; }"
        const val MIXED_VERTEX_SHADER = "layout(location=0) in vec3 p; layout(location=2) in vec2 light; " +
                "layout(location=3) in ivec2 pair; layout(location=4) in uint mask; layout(location=5) in vec4 c; out vec4 paint;" +
                "void main(){ gl_Position=vec4(p,1.0); bool ok=all(equal(light,vec2(-2,12))) && all(equal(pair,ivec2(-7,1024)))" +
                " && mask==0x80000000u; paint=ok ? c : vec4(0,1,0,1); }"
        const val MAX_CHANNEL = 255
        const val INVALID_COMPONENTS = 5
        const val STRIDE = 16
    }
}
