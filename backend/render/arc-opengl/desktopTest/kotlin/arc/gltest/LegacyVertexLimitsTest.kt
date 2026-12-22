package arc.gltest

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL44C
import java.nio.ByteBuffer

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class LegacyVertexLimitsTest {

    @Test
    fun rejectsUnsupportedStride() = withPassContext {
        assumeTrue(GL.getCapabilities().OpenGL44) { "GL 4.4 introduced the device stride limit" }
        val maximum = NativeGl.glGetInteger(GL44C.GL_MAX_VERTEX_ATTRIB_STRIDE)
        assumeTrue(maximum < Int.MAX_VALUE)
        val source = DirectJvmBuffer(ByteBuffer.allocateDirect(0))
        val layout = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        fun stride(bytes: Int) = object : VertexFormat by layout {
            override val nextOffset = bytes
        }
        LegacyArray(DrawerMode.TRIANGLES, stride(maximum), source, 0).use { array ->
            array.bind()
            checkVertexStride(0, maximum)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LegacyArray(DrawerMode.TRIANGLES, stride(maximum + 1), source, 0).close()
        }
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }
}
