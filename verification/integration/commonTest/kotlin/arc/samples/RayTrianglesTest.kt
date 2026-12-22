package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import arc.raytracing.RayTriangles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

@Suppress("MagicNumber") // Explicit triangle geometry and byte ranges.
internal class RayTrianglesTest : GeometryFixture() {

    private fun view(format: VertexFormat, vertices: Int, offset: Long = 0): VertexBufferView {
        val storage = device.createBuffer(BufferDescription(offset + vertices * format.nextOffset, setOf(BufferUsage.VERTEX)))
        return VertexBufferView(BufferRange(storage, offset), format, vertices = vertices)
    }

    @Test
    fun usesSharedActiveVertexCount() {
        val position = view(VertexFormat.builder().add(VertexFormatElement.POSITION).build(), 9)
        val color = view(VertexFormat.builder().add(VertexFormatElement.COLOR).build(), 3)
        val triangles = RayTriangles(Mesh(listOf(position, color), rayTracingInput = true), 1)
        assertSame(position, triangles.stream)
        assertEquals(3, triangles.vertexCount)
        assertEquals(36L, triangles.vertexBytes)
        assertEquals(0L, triangles.offset)
    }

    @Test
    fun resolvesPositionAndIndexBias() {
        val color = view(VertexFormat.builder().add(VertexFormatElement.COLOR).build(), 3)
        val position = view(VertexFormat.builder().add(VertexFormatElement.UV).add(VertexFormatElement.POSITION).build(), 6, 16)
        val layout = VertexLayout(listOf(
            VertexBinding(color.format, locations = mapOf(0 to 1)),
            VertexBinding(position.format, locations = mapOf(0 to 2, 1 to 0))
        ))
        val storage = device.createBuffer(BufferDescription(16, setOf(BufferUsage.INDEX)))
        val index = IndexBuffer(BufferRange(storage), IndexType.UINT16, 3, 1, 2)
        val triangles = RayTriangles(Mesh(listOf(color, position), index, rayTracingInput = true, layout = layout), 1)
        assertSame(position, triangles.stream)
        assertSame(index, triangles.indices)
        assertEquals(4, triangles.vertexCount)
        assertEquals(120L, triangles.vertexBytes)
        assertEquals(64L, triangles.offset)
    }

    @Test
    fun rejectsInvalidPositionLayout() {
        val position = view(VertexFormat.builder().add(VertexFormatElement.POSITION).build(), 3)
        val missing = VertexLayout(listOf(VertexBinding(position.format, locations = mapOf(0 to 1))))
        assertFailsWith<IllegalArgumentException> { RayTriangles(Mesh(listOf(position), rayTracingInput = true, layout = missing), 1) }

        val different = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.UV).build()
        val mismatched = VertexLayout(listOf(VertexBinding(different)))
        assertFailsWith<IllegalArgumentException> {
            RayTriangles(Mesh(listOf(position), rayTracingInput = true, layout = mismatched), 1)
        }
    }
}
