package arc.gltest

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestReporter
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengles.GLES.getCapabilities
import java.nio.ByteBuffer
import java.nio.ByteOrder

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class BaseVertexProfileTest {

    @Test
    fun reportsRealBaseVertex(report: TestReporter) = withPbuffer {
        val caps = getCapabilities()
        val core = caps.GLES32
        val ext = caps.GL_EXT_draw_elements_base_vertex
        val oes = caps.GL_OES_draw_elements_base_vertex
        report.publishEntry("GLES base vertex", "core=$core, EXT=$ext, OES=$oes, base instance=${caps.GL_EXT_base_instance}")
        assertEquals(core || ext || oes, NativeContext.capabilities.geometry.baseVertex)
    }

    @Test
    fun biasesPlainIndexedDraws() = withPbuffer {
        VertexArrayScene().use { scene ->
            val format = scene.command(0).mesh.vertices.single().format
            val positions = ByteBuffer.allocateDirect(6 * format.nextOffset).order(ByteOrder.nativeOrder())
            // The first three vertices are degenerate; only a native bias of three reaches the triangle.
            val triangle = floatArrayOf(-1f, -1f, 0f, 3f, -1f, 0f, -1f, 3f, 0f)
            positions.asFloatBuffer().put(triangle.size, triangle)
            val elements = ByteBuffer.allocateDirect(3 * Int.SIZE_BYTES).order(ByteOrder.nativeOrder())
            elements.asIntBuffer().put(intArrayOf(0, 1, 2))
            scene.buffer(BufferUsage.VERTEX, positions).use { vertices ->
                scene.buffer(BufferUsage.INDEX, elements).use { indices ->
                    val view = VertexBufferView(BufferRange(vertices), format, vertices = 6)
                    val mesh = Mesh(view, IndexBuffer(BufferRange(indices), IndexType.UINT32, 3, baseVertex = 3))
                    NativeGl.glVertexAttrib4f(1, 1f, 0f, 0f, 1f)
                    NativeGl.glClearColor(0f, 0f, 1f, 1f)
                    NativeGl.glClear(NativeGl.GL_COLOR_BUFFER_BIT)
                    if (scene.device.capabilities.geometry.baseVertex) {
                        NativeContext.drawer.draw(mesh)
                        scene.assertPixel(CHANNEL_MAX, 0)
                    } else {
                        assertThrows(IllegalArgumentException::class.java) { NativeContext.drawer.draw(mesh) }
                        scene.assertPixel(0, 0, CHANNEL_MAX)
                    }
                    assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
                }
            }
        }
    }

    private companion object {

        const val CHANNEL_MAX = 255
    }
}
