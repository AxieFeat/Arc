package arc.samples

import arc.ArcObjectProvider
import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.AbstractGraphicsDevice
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GeometryCapabilities
import arc.graphics.GeometryDraw
import arc.graphics.IndexedCommands
import arc.graphics.MemoryUsage
import arc.graphics.PixelFormat
import arc.graphics.RenderCapabilities
import arc.graphics.TextureCapabilities
import arc.graphics.TextureSampling
import arc.graphics.TextureUsage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import arc.util.Color
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("MagicNumber")
class GeometryTest {

    private val context = Context()
    private val device = context.device

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun validatesBeforeAllocation() {
        val usage = mutableSetOf(BufferUsage.VERTEX)
        for (size in listOf(0L, -1L, 0xffffffffL, Long.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> { device.createBuffer(BufferDescription(size, usage)) }
        }
        assertFailsWith<IllegalArgumentException> { device.createBuffer(BufferDescription(8, usage, MemoryUsage.READBACK)) }
        assertFailsWith<IllegalArgumentException> { device.createBuffer(BufferDescription(8, setOf(BufferUsage.INDIRECT))) }
        assertEquals(0, device.commands)
        val buffer = device.createBuffer(BufferDescription(8, usage))
        usage.clear()
        assertTrue(BufferUsage.VERTEX in buffer.usage)
        assertFailsWith<IllegalArgumentException> { BufferRange(buffer, Long.MAX_VALUE, 2) }
        assertFailsWith<IllegalArgumentException> { buffer.copyTo(buffer, 1) }
        assertEquals(1, device.commands)
    }

    @Test
    fun indirectRanges() {
        context.limits = context.limits.copy(maxIndirectDraws = 2)
        val buffer = device.createBuffer(BufferDescription(48, setOf(BufferUsage.INDIRECT)))
        val arguments = BufferRange(buffer, 4)
        val count = BufferRange(buffer, 0, 4)
        assertEquals(44L, IndexedCommands(arguments, 2, 24, count).bytes)
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, 2, 28) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, 2, 22) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(BufferRange(buffer, 1), 1) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, 1, count = BufferRange(buffer, 47)) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, Int.MAX_VALUE, Int.MAX_VALUE - 3) }
        buffer.close()
    }

    @Test
    fun tracksInitializedSpans() {
        val usage = setOf(BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION)
        val storage = device.createBuffer(BufferDescription(16, usage))
        packed(8) { data ->
            data.position(4)
            assertFailsWith<IllegalArgumentException> { storage.write(data, Long.MAX_VALUE) }
            assertFailsWith<IllegalArgumentException> { storage.write(data, bytes = 5) }
            storage.write(data, 0)
            storage.write(data, 8)
            assertFailsWith<IllegalArgumentException> { storage.requireInitialized(0, 12) }
            storage.write(data, 4)
            storage.requireInitialized(0, 12)
            assertFailsWith<IllegalArgumentException> { storage.copyTo(storage, 8, 0, 4) }
            assertEquals(4, data.position())
        }
        assertEquals(4, device.commands)
        storage.close()
        assertFailsWith<IllegalStateException> { storage.requireInitialized(0, 1) }
        context.resourceGeneration++
        assertFailsWith<IllegalStateException> { device.createBuffer(BufferDescription(8, usage)) }
    }

    @Test
    fun publishesOnlyCompleteRecords() {
        val format = InstanceFormat.TRANSFORM_COLOR
        InstanceBuffer.create(format, 2, device = device).use { instances ->
            instances.update {
                add(Matrix4(), Color.WHITE)
                add(Matrix4(), Color.BLACK)
            }
            val storage = instances.range.buffer as Memory
            val previous = storage.data.copyOf()
            assertFailsWith<IllegalArgumentException> { instances.update(0, 2) { add(Matrix4(), Color.BLACK) } }
            assertFailsWith<IllegalArgumentException> { instances.update { repeat(3) { add(Matrix4(), Color.RED) } } }
            assertFailsWith<IllegalStateException> { instances.update { error("aborted") } }
            assertContentEquals(previous, storage.data)
            assertEquals(2, instances.count)
            instances.update(1, 1) { add(Matrix4(), Color.WHITE) }
            assertContentEquals(previous.copyOfRange(0, 68), storage.data.copyOfRange(0, 68))
            assertEquals((-1).toByte(), storage.data[132])
            assertFailsWith<IllegalArgumentException> { instances.checkRange(Int.MAX_VALUE, 1) }
            instances.update {}
            assertEquals(0, instances.count)
            assertEquals(0, instances.activeBytes)
        }
    }

    @Test
    fun packsCustomAndBorrowedData() {
        val storage = device.createBuffer(BufferDescription(96, setOf(BufferUsage.VERTEX))) as Memory
        val format = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
        InstanceBuffer.view(BufferRange(storage, 8, 8), format, 2).use { instances ->
            instances.update {
                add(byteArrayOf(1, 2, 3, 4))
                add(byteArrayOf(5, 6, 7, 8))
            }
            assertFailsWith<IllegalArgumentException> { instances.update { add(byteArrayOf(1)) } }
            assertEquals(2, instances.count)
        }
        storage.requireInitialized(8, 8)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), storage.data.copyOfRange(8, 16))
        InstanceBuffer.view(BufferRange(storage, 16), InstanceFormat.TRANSFORM, 1).use { instances ->
            instances.update { add(Matrix4()) }
            assertEquals(64, instances.activeBytes)
        }
    }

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

    private class Context : TestRenderContext() {

        var limits = GeometryCapabilities(4096, 2, 8, 128, 127, indexed = true, instancing = true)
        override val capabilities get() = RenderCapabilities(geometry = limits)
        override val device = Device(this)
    }

    private class Device(context: Context) : AbstractGraphicsDevice(context) {

        var commands = 0

        override fun allocate(description: BufferDescription): Memory {
            commands++
            return Memory(this, description)
        }

        override fun allocateTexture(width: Int, height: Int, rgba: ByteArray) = error("Unexpected texture")
        override fun allocateTarget(description: arc.graphics.Attachment) = error("Unexpected target")
        override fun allocateSampler(sampling: TextureSampling) = error("Unexpected sampler")
    }

    private class Memory(private val owner: Device, description: BufferDescription) : AbstractGraphicsBuffer(owner, description) {

        val data = ByteArray(size.toInt())
        override val isReady = true

        override fun upload(data: PlatformBuffer, offset: Int, bytes: Int) {
            owner.commands++
            val position = data.position()
            data.readByteArray(bytes).copyInto(this.data, offset)
            data.position(position)
        }

        override fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
            error("Unexpected transfer")
        }

        override fun download(offset: Int, bytes: Int) = error("Unexpected readback")
        override fun destroy() = Unit
    }
}
