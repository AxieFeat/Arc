package arc.samples

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.PixelRect
import arc.graphics.RenderTarget
import arc.graphics.renderTo
import arc.graphics.scopedPass
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import arc.texture.EmptyTexture
import arc.texture.Texture
import arc.texture.TextureFormat
import arc.texture.TextureLoader
import com.ditchoom.buffer.PlatformBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

@Suppress("MagicNumber") // Byte offsets in these test vectors are intentionally explicit.
internal class CoreGraphicsContractsTest : GeometryFixture() {

    @Test
    fun addressesNestedBufferRanges() {
        val source = RecordingBuffer(32)
        val destination = RecordingBuffer(64)
        val range = BufferRange(source, 8, 16).slice(3, 5)
        val other = BufferRange(destination, 24, 6)
        assertEquals(11L, range.offset)
        assertEquals(0L, range.slice(5).size)

        packed(8) { data ->
            data.position(4)
            range.write(data, 1)
            assertEquals(12L to 4, source.writeAt)
            assertEquals(4, data.position())
            assertFailsWith<IllegalArgumentException> { range.write(data, 2) }
        }
        range.copyTo(other, 3, 2, 1)
        assertEquals(Triple(13L, 25L, 3L), source.copyAt)
        assertFailsWith<IllegalArgumentException> { range.copyTo(other, 3, 3, 0) }
        assertFailsWith<IllegalArgumentException> { range.copyTo(other, 3, 0, 4) }
        assertEquals(1, source.copies)
        range.read(offset = 2)
        assertEquals(13L to 3, source.readAt)
        assertFailsWith<IllegalArgumentException> { range.read(3, 3) }
    }

    @Test
    fun checksLongBoundariesBeforeNarrowing() {
        // A virtual allocation exercises address arithmetic without allocating gigabytes.
        val source = RecordingBuffer(Long.MAX_VALUE)
        val range = BufferRange(source)
        assertFailsWith<IllegalArgumentException> { source.read() }
        assertFailsWith<IllegalArgumentException> { range.read() }
        assertFailsWith<IllegalArgumentException> { range.slice(Long.MIN_VALUE) }
        assertFailsWith<IllegalArgumentException> { range.slice(Long.MAX_VALUE, 1) }

        val tail = range.slice(Long.MAX_VALUE - 4)
        assertFailsWith<IllegalArgumentException> { tail.slice(1, Long.MAX_VALUE) }
        tail.read(1)
        assertEquals(Long.MAX_VALUE - 3 to 3, source.readAt)
        tail.read(4)
        assertEquals(Long.MAX_VALUE to 0, source.readAt)
    }

    @Test
    fun suppliesBorrowedTextureBytesToTheCorrectOverload() {
        val image = byteArrayOf(1, 2, 3, 4)
        val rejected = IllegalArgumentException("Upload failed")
        val loader = object : TextureLoader {
            override val format = TextureFormat.RAW

            override fun load(buffer: PlatformBuffer): Texture {
                assertEquals(0, buffer.position())
                assertContentEquals(image, buffer.readByteArray(buffer.remaining()))
                return EmptyTexture
            }

            override fun load(buffer: PlatformBuffer, width: Int, height: Int): Texture {
                assertEquals(1, width)
                assertEquals(1, height)
                assertContentEquals(image, buffer.readByteArray(buffer.remaining()))
                throw rejected
            }
        }
        val texture = loader.load(image)
        assertSame(EmptyTexture, texture)
        val failure = assertFailsWith<IllegalArgumentException> { loader.load(image, 1, 1) }
        assertSame(rejected, failure)
        assertSame(texture, loader.load(image))
    }

    @Test
    fun restoresNestedTargetAndViewport() {
        val context = PassContext()
        val previous = context.viewport
        val inner = PixelRect(1, 2, 3, 4)
        val result = context.scopedPass(emptySet()) {
            setViewport(inner.x, inner.y, inner.width, inner.height)
            val value = renderTo(Target, setOf(1)) {
                assertSame(context, this)
                assertSame(Target, context.target)
                assertEquals(PixelRect(0, 0, Target.width, Target.height), context.viewport)
                "drawn"
            }
            assertEquals(inner, context.viewport)
            assertNull(context.target)
            value
        }
        assertEquals("drawn", result)
        assertEquals(previous, context.viewport)
        assertEquals(listOf<Set<Int>?>(emptySet(), setOf(1)), context.openedUnits)
        assertEquals(2, context.closed)
    }

    @Test
    fun closesPassIfBindingOrDrawingFails() {
        val context = PassContext()
        val previous = context.viewport
        val expected = IllegalStateException("Drawing failed")
        val actual = assertFailsWith<IllegalStateException> {
            context.renderTo(Target) { throw expected }
        }
        assertSame(expected, actual)
        assertNull(context.target)
        assertEquals(previous, context.viewport)

        context.rejectTarget = true
        assertFailsWith<IllegalArgumentException> {
            context.renderTo(Target) { error("Body must not run when binding fails") }
        }
        assertEquals(listOf<Set<Int>?>(null, null), context.openedUnits)
        assertEquals(2, context.closed)
    }

    @Test
    fun appendsInstancesWithTheSameRulesAsACompleteLayout() {
        val mesh = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val instance = VertexFormat.builder()
            .add(VertexFormatElement.NORMAL)
            .add(VertexFormatElement.PADDING)
            .add(VertexFormatElement.UV)
            .build()
        val meshBinding = VertexBinding(mesh, locations = mapOf(0 to 4))
        val base = VertexLayout(listOf(meshBinding))
        val locations = mutableMapOf(0 to 6)
        val binding = VertexBinding(instance, VertexInputRate.INSTANCE, locations)
        val appended = base.withInstances(binding)
        assertEquals(VertexLayout(listOf(meshBinding, binding)), appended)
        assertEquals(listOf(6, 3), appended.streams.last().attributes.map { it.location })

        for (invalid in listOf(mapOf(0 to 4), mapOf(0 to 3), mapOf(1 to 7), mapOf(3 to 7), mapOf(-1 to 7))) {
            val bad = binding.copy(locations = invalid)
            assertFailsWith<IllegalArgumentException> { base.withInstances(bad) }
            assertFailsWith<IllegalArgumentException> { VertexLayout(listOf(meshBinding, bad)) }
        }
        locations.clear()
        instance.clear()
        assertEquals(listOf(6, 3), appended.streams.last().attributes.map { it.location })
    }

    @Test
    fun requiresAnAdjacentInBoundsPaddingByteForFourComponentFetch() {
        val format = VertexFormat.builder().add(VertexFormatElement.NORMAL).add(VertexFormatElement.PADDING).build()
        val nonAdjacent = object : VertexFormat by format {
            override val nextOffset = 5
            override fun getOffset(index: Int) = if (index == 1) 4 else format.getOffset(index)
        }
        val absent = object : VertexFormat by format {
            override val nextOffset = 3
        }
        for (custom in listOf(nonAdjacent, absent)) {
            assertFalse(VertexLayout(listOf(VertexBinding(custom))).streams.single().attributes.single().padded)
        }
    }

    private class PassContext : TestRenderContext() {

        var target: RenderTarget? = null
        var viewport = PixelRect(1, 2, 8, 8)
        var closed = 0
        var rejectTarget = false
        val openedUnits = mutableListOf<Set<Int>?>()

        override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
            openedUnits.add(textureUnits)
            val previousTarget = target
            val previousViewport = viewport
            return AutoCloseable {
                target = previousTarget
                viewport = previousViewport
                closed++
            }
        }

        override fun bindTarget(target: RenderTarget?) {
            require(!rejectTarget)
            this.target = target
        }

        override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
            viewport = PixelRect(x, y, width, height)
        }
    }

    private object Target : RenderTarget {

        override val width = 8
        override val height = 4
        override val depthStencil = false
        override val colorTexture = EmptyTexture

        override fun resize(width: Int, height: Int) = error("Unexpected resize")
        override fun cleanup() = error("Borrowed target must not be closed")
    }

    private class RecordingBuffer(override val size: Long) : GraphicsBuffer {

        override val device get() = error("No actual device is used")
        override val usage = setOf(BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION)
        override val memoryUsage = MemoryUsage.STATIC
        override val isReady = true
        var writeAt: Pair<Long, Int>? = null
        var readAt: Pair<Long, Int>? = null
        var copyAt: Triple<Long, Long, Long>? = null
        var copies = 0

        override fun write(data: PlatformBuffer, offset: Long, bytes: Int) {
            writeAt = offset to bytes
        }

        override fun copyTo(destination: GraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
            copyAt = Triple(sourceOffset, destinationOffset, bytes)
            copies++
        }

        override fun read(offset: Long, bytes: Int): ByteArray {
            readAt = offset to bytes
            return byteArrayOf()
        }

        override fun requireInitialized(offset: Long, bytes: Long) = Unit
        override fun cleanup() = Unit
    }
}
