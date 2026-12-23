package arc.gltest

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBufferView
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestReporter
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.ByteBuffer
import java.nio.ByteOrder

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class InstanceSliceTest {

    @Test
    fun reusesArraysAcrossDrawOrigins(report: TestReporter) = withPbuffer {
        val records = 257
        VertexArrayScene(records).use { scene ->
            val stats = scene.device.statistics
            stats.enabled = true
            repeat(2) {
                for (first in 0 until records) {
                    scene.submit(first)
                    scene.submit(first, withIndex = true)
                }
                scene.assertPixel(CHANNEL_MAX, 0)
            }
            report.publishEntry("VAOs for twice $records array/index draw pairs", stats.geometryCacheMisses.toString())
            assertEquals(if (hasBaseInstance) 2L else records * 4L, stats.geometryCacheMisses)
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        }
    }

    @Test
    fun addsSliceAndDrawOffsetsOnce() = withPbuffer {
        VertexArrayScene(8).use { scene ->
            for (indexed in listOf(false, true)) {
                // Buffer starts on record 3. InstanceID still starts at zero for each draw.
                scene.submitRange(offset = 3, first = 2, amount = 1, withIndex = indexed)
                scene.assertPixel(0, CHANNEL_MAX, 0)
                scene.submitRange(offset = 3, first = 2, amount = 2, withIndex = indexed)
                scene.assertPixel(CHANNEL_MAX, 0, CHANNEL_MAX)
                scene.submitRange(offset = 3, first = 1, amount = 1, withIndex = indexed)
                scene.assertPixel(CHANNEL_MAX, 0, 0)
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        }
    }

    @Test
    fun combinesVertexAndInstanceBias() = withPbuffer {
        VertexArrayScene(4).use { scene ->
            val supportsBias = scene.device.capabilities.geometry.baseVertex
            for (type in listOf(IndexType.UINT16, IndexType.UINT32)) {
                for (bias in listOf(3, -3)) {
                    if (supportsBias) drawBiased(scene, bias, type) else {
                        assertThrows(IllegalArgumentException::class.java) { drawBiased(scene, bias, type) }
                    }
                }
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        }
    }

    private fun drawBiased(scene: VertexArrayScene, bias: Int, type: IndexType) {
        val source = scene.command(0)
        val format = source.mesh.vertices.single().format
        val positions = ByteBuffer.allocateDirect(6 * format.nextOffset).order(ByteOrder.nativeOrder())
        // The unused three vertices coincide; a draw which ignores the signed bias cannot color the probe.
        val triangle = floatArrayOf(-1f, -1f, 0f, 3f, -1f, 0f, -1f, 3f, 0f)
        positions.asFloatBuffer().put(if (bias > 0) triangle.size else 0, triangle)
        val elements = ByteBuffer.allocateDirect(6 * type.bytes).order(ByteOrder.nativeOrder())
        for (index in 0 until 3) {
            val value = if (bias > 0) index else index - bias
            val offset = (3 + index) * type.bytes
            if (type == IndexType.UINT16) elements.putShort(offset, value.toShort()) else elements.putInt(offset, value)
        }
        scene.buffer(BufferUsage.VERTEX, positions).use { vertices ->
            scene.buffer(BufferUsage.INDEX, elements).use { indices ->
                val view = VertexBufferView(BufferRange(vertices), format, vertices = 6)
                val range = BufferRange(indices, type.bytes.toLong(), 5L * type.bytes)
                val index = IndexBuffer(range, type, 4, firstIndex = 1, baseVertex = bias)
                NativeGl.glClearColor(0f, 0f, 1f, 1f)
                NativeGl.glClear(NativeGl.GL_COLOR_BUFFER_BIT)
                NativeContext.drawer.draw(Mesh(view, index), MeshSection(1, 3), source.instances, count = 2, firstInstance = 1)
                scene.assertPixel(CHANNEL_MAX, 0, CHANNEL_MAX)
            }
        }
    }

    private companion object {

        const val CHANNEL_MAX = 255
    }
}
