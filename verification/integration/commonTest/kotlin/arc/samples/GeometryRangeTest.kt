package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GeometryDraw
import arc.graphics.PixelFormat
import arc.graphics.RenderCapabilities
import arc.graphics.TextureCapabilities
import arc.graphics.TextureSampling
import arc.graphics.TextureUsage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
internal class GeometryRangeTest : GeometryFixture() {

    @Test
    fun snapshotsBindingsAndPadding() {
        val format = VertexFormat.builder()
            .add(VertexFormatElement.NORMAL)
            .add(VertexFormatElement.PADDING)
            .add(VertexFormatElement.UV)
            .build()
        val snapshot = VertexLayout(listOf(VertexBinding(format)))
        val attributes = snapshot.streams.single().attributes
        assertEquals(listOf(0, 2), attributes.map { it.location })
        assertTrue(attributes.first().normalized && attributes.first().padded)
        assertFalse(attributes.last().integer)
        assertEquals(4, attributes.last().offset)
        val explicit = VertexLayout(listOf(VertexBinding(format, locations = mapOf(2 to 7))))
        assertEquals(7, explicit.streams.single().attributes.last().location)
        assertFailsWith<IllegalArgumentException> { VertexLayout(listOf(VertexBinding(format, locations = mapOf(2 to 0)))) }
        format.clear()
        assertEquals(12, snapshot.streams.single().stride)
    }

    @Test
    fun queriesTextureSupport() {
        val none = RenderCapabilities().textures
        assertFalse(none.supports(PixelFormat.RGBA8, TextureUsage.SAMPLED))
        val textures = TextureCapabilities(rgba8 = true, targets = true)
        assertTrue(textures.supports(PixelFormat.RGBA8, TextureUsage.SAMPLED, filtering = TextureSampling.LINEAR))
        assertFalse(textures.supports(PixelFormat.RGBA16F, TextureUsage.SAMPLED))
        assertFalse(textures.supports(PixelFormat.RGBA8, TextureUsage.COLOR_ATTACHMENT, samples = 4))
        assertFalse(textures.supports(PixelFormat.RGBA8, TextureUsage.SAMPLED, dimensions = 3))
    }

    @Test
    fun checksStreamLimits() {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val storage = device.createBuffer(BufferDescription(96, setOf(BufferUsage.VERTEX)))
        packed(96) { storage.write(it) }
        val first = VertexBufferView(BufferRange(storage, 0, 36), format, vertices = 3)
        val second = VertexBufferView(BufferRange(storage, 36, 36), format, vertices = 3)
        val draw = GeometryDraw(Mesh(listOf(first, second)), MeshSection(0, 3), null, 1, 0)
        draw.validate(device)
        context.limits = context.limits.copy(maxVertexBindings = 1)
        assertFailsWith<IllegalArgumentException> { draw.validate(device) }
        context.limits = context.limits.copy(maxVertexBindings = 2, maxVertexAttributes = 1)
        assertFailsWith<IllegalArgumentException> { draw.validate(device) }
        context.limits = context.limits.copy(maxVertexAttributes = 2)
        val unaligned = VertexBufferView(BufferRange(storage, 1, 36), format, vertices = 3)
        assertFailsWith<IllegalArgumentException> {
            GeometryDraw(Mesh(unaligned), MeshSection(0, 3), null, 1, 0).validate(device)
        }
    }

    @Test
    fun checksIndexAndInstanceRanges() {
        val usage = setOf(BufferUsage.VERTEX, BufferUsage.INDEX)
        val storage = device.createBuffer(BufferDescription(64, usage))
        packed(64) { storage.write(it) }
        val vertices = VertexBufferView(BufferRange(storage), VertexFormat.builder().add(VertexFormatElement.POSITION).build(), vertices = 3)
        val range = BufferRange(storage, 36, 16)
        assertFailsWith<IllegalArgumentException> { IndexBuffer(range, IndexType.UINT32, 4, 1) }
        assertFailsWith<IllegalArgumentException> { IndexBuffer(BufferRange(storage, 1), IndexType.UINT16, 1) }
        val mesh = Mesh(vertices, IndexBuffer(range, IndexType.UINT32, 3, 1))
        val draw = GeometryDraw(mesh, MeshSection(1, 2), null, 1, 0)
        assertEquals(44L, draw.indexOffset)
        draw.validate(device)
        assertFailsWith<IllegalArgumentException> { draw.validate(Context().device) }
        context.limits = context.limits.copy(indexed = false)
        assertFailsWith<IllegalArgumentException> { draw.validate(device) }
    }
}
