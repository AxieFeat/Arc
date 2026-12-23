package arc.graphics

import arc.buffer.nioView
import arc.graphics.vertex.VertexAttribute
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import com.ditchoom.buffer.PlatformBuffer

/**
 * Shared storage and VAO lifetime for GL and ES contexts. A layout includes input rates.
 */
abstract class ImmediateGraphicsDevice(context: RenderContext) : ImmediateBufferDevice(context), AutoCloseable {

    private val arrays = linkedMapOf<VertexArrayKey, Int>()
    private val buffers = mutableSetOf<ImmediateBuffer>()
    private var spareLookup: VertexArrayKey.Lookup? = null

    /** True when [issue] supplies the first instance to the native draw instead of shifting its attribute pointers. */
    protected open val nativeBaseInstance: Boolean get() = false

    final override fun allocate(description: BufferDescription): GraphicsBuffer {
        return ImmediateBuffer(description).also { buffers.add(it) }
    }

    fun draw(draw: GeometryDraw) {
        // A custom buffer getter can reenter this device on the same thread.
        // Never let an inner draw overwrite the outer lookup while its bindings are being prepared.
        val lookup = spareLookup ?: VertexArrayKey.Lookup()
        spareLookup = null
        try {
            val index = (draw.mesh.indices?.range?.buffer as? ImmediateBuffer)?.id ?: 0
            lookup.start(draw.layout, index)
            val vertices = draw.mesh.vertices
            for (slot in vertices.indices) {
                val vertex = vertices[slot]
                if (vertex is VertexBufferView) {
                    lookup.add((vertex.range.buffer as ImmediateBuffer).id, vertex.range.offset)
                } else {
                    lookup.add(legacyId(vertex), 0L)
                }
            }
            draw.instances?.let {
                val range = it.range
                val offset = if (nativeBaseInstance) range.offset else range.offset + draw.firstInstance.toLong() * it.format.nextOffset
                lookup.add((range.buffer as ImmediateBuffer).id, offset)
            }
            val array = arrays[lookup.key]
            // A host can bind another VAO between Arc draws; a cache hit still binds our actual array.
            if (array != null) bindArray(array) else buildArray(draw.layout, lookup.freeze())
        } finally {
            spareLookup = lookup
        }
        issue(draw)
        statistics.recordDraw(draw.count)
    }

    private fun buildArray(layout: VertexLayout, key: VertexArrayKey) {
        if (arrays.size == MAX_ARRAYS) {
            val oldest = arrays.iterator()
            deleteArray(oldest.next().value)
            oldest.remove()
        }
        val created = createArray(key.index)
        try {
            for (slot in 0 until key.size) {
                val stream = layout.streams[slot]
                val divisor = if (stream.rate == VertexInputRate.INSTANCE) 1 else 0
                bindStream(key.buffer(slot))
                for (input in stream.attributes) {
                    attribute(input, stream.stride, key.offset(slot) + input.offset, divisor)
                }
            }
            arrays[key] = created
            statistics.recordGeometryCacheMiss()
        } catch (failure: Throwable) {
            deleteArray(created)
            throw failure
        }
    }

    fun invalidate(id: Int) {
        val iterator = arrays.iterator()
        while (iterator.hasNext()) {
            val (key, array) = iterator.next()
            if (key.references(id)) {
                deleteArray(array)
                iterator.remove()
            }
        }
    }

    final override fun close() {
        try {
            releaseBackendResources()
        } finally {
            arrays.values.forEach(::deleteArray)
            arrays.clear()
            spareLookup = null
            buffers.toList().forEach { it.cleanup() }
        }
    }

    protected abstract fun legacyId(buffer: VertexBuffer): Int
    protected abstract fun createArray(index: Int): Int
    protected abstract fun bindArray(id: Int)
    protected abstract fun deleteArray(id: Int)
    protected abstract fun bindStream(id: Int)
    protected abstract fun attribute(input: VertexAttribute, stride: Int, offset: Long, divisor: Int)
    protected abstract fun issue(draw: GeometryDraw)

    private inner class ImmediateBuffer(description: BufferDescription) : AbstractGraphicsBuffer(this, description) {

        val id = createStorage()
        private val readback = if (memoryUsage == MemoryUsage.READBACK) ReadbackFence() else null

        init {
            check(id != 0) { "Could not allocate a buffer name" }
            try {
                transfers.allocate(id, size, memoryUsage)
            } catch (failure: Throwable) {
                deleteStorage(id)
                throw failure
            }
        }

        override val isReady: Boolean
            get() {
                checkOpen()
                return readback?.ready(false, ::await, ::deleteFence) ?: true
            }

        override fun upload(data: PlatformBuffer, offset: Int, bytes: Int) {
            val view = data.nioView()
            require(view.isDirect) { "A direct upload buffer is required" }
            view.limit(view.position() + bytes)
            transfers.write(id, offset.toLong(), view, memoryUsage == MemoryUsage.STREAM && bytes.toLong() == size)
        }

        override fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
            val target = destination as ImmediateBuffer
            transfers.copy(id, target.id, sourceOffset, destinationOffset, bytes)
            target.readback?.record(::fence, ::deleteFence)
        }

        override fun download(offset: Int, bytes: Int): ByteArray {
            awaitReadback()
            return transfers.read(id, offset, bytes)
        }

        override fun downloadInto(offset: Int, destination: ByteArray, destinationOffset: Int, bytes: Int) {
            awaitReadback()
            transfers.readInto(id, offset, destination, destinationOffset, bytes)
        }

        private fun awaitReadback() {
            check(readback?.ready(true, ::await, ::deleteFence) == true) { "Buffer fence timed out" }
        }

        override fun destroy() {
            checkOpen()
            readback?.clear(::deleteFence)
            invalidate(id)
            deleteStorage(id)
            buffers.remove(this)
        }
    }

    companion object {

        private const val MAX_ARRAYS = 256

        // Conservative portable limits for the legacy vertex pointer API.
        fun limits(attributes: Int, baseVertex: Boolean) = GeometryCapabilities(
            maxBufferSize = Int.MAX_VALUE.toLong(),
            maxVertexBindings = attributes,
            maxVertexAttributes = attributes,
            maxVertexStride = 2048,
            maxAttributeOffset = 2047,
            indexed = true,
            instancing = true,
            baseVertex = baseVertex,
            firstInstance = true,
            readback = true,
            triangleFans = true
        )
    }
}
