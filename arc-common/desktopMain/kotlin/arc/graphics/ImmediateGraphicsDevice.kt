package arc.graphics

import arc.buffer.nioView
import arc.graphics.vertex.VertexAttribute
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import com.ditchoom.buffer.PlatformBuffer

/**
 * Entry points for native buffer objects and synchronization.
 */
abstract class ImmediateBufferDevice(context: RenderContext) : AbstractGraphicsDevice(context) {

    protected abstract val transfers: ImmediateTransfers
    protected abstract fun createStorage(): Int
    protected abstract fun deleteStorage(id: Int)
    protected abstract fun fence(): Long
    protected abstract fun await(fence: Long, block: Boolean): Boolean
    protected abstract fun deleteFence(fence: Long)
}

/**
 * Shared storage and VAO lifetime for GL and ES contexts. A layout includes input rates.
 */
abstract class ImmediateGraphicsDevice(context: RenderContext) : ImmediateBufferDevice(context), AutoCloseable {

    private data class Binding(val id: Int, val offset: Long)
    private data class Key(val layout: VertexLayout, val bindings: List<Binding>, val index: Int)

    private val arrays = linkedMapOf<Key, Int>()
    private val buffers = mutableSetOf<ImmediateBuffer>()

    final override fun allocate(description: BufferDescription): GraphicsBuffer {
        return ImmediateBuffer(description).also { buffers.add(it) }
    }

    fun draw(draw: GeometryDraw) {
        val bindings = buildList {
            for (vertex in draw.mesh.vertices) {
                if (vertex is VertexBufferView) {
                    add(Binding((vertex.range.buffer as ImmediateBuffer).id, vertex.range.offset))
                } else {
                    add(Binding(legacyId(vertex), 0L))
                }
            }

            draw.instances?.let {
                val offset = it.range.offset + draw.firstInstance.toLong() * it.format.nextOffset
                add(Binding((it.range.buffer as ImmediateBuffer).id, offset))
            }
        }
        val index = (draw.mesh.indices?.range?.buffer as? ImmediateBuffer)?.id ?: 0
        val key = Key(draw.layout, bindings, index)
        val array = arrays[key]
        if (array != null) {
            bindArray(array)
        } else {
            if (arrays.size == MAX_ARRAYS) deleteArray(arrays.remove(arrays.keys.first())!!)
            val created = createArray(index)
            try {
                bindings.forEachIndexed { i, binding ->
                    val stream = draw.layout.streams[i]
                    val divisor = if (stream.rate == VertexInputRate.INSTANCE) 1 else 0
                    bindStream(binding.id)
                    for (input in stream.attributes) {
                        attribute(input, stream.stride, binding.offset + input.offset, divisor)
                    }
                }
                arrays[key] = created
                statistics.recordGeometryCacheMiss()
            } catch (failure: Throwable) {
                deleteArray(created)
                throw failure
            }
        }
        issue(draw)
        statistics.recordDraw(draw.count)
    }

    fun invalidate(id: Int) {
        val iterator = arrays.iterator()
        while (iterator.hasNext()) {
            val (key, array) = iterator.next()
            if (key.index == id || key.bindings.any { it.id == id }) {
                deleteArray(array)
                iterator.remove()
            }
        }
    }

    final override fun close() {
        arrays.values.forEach(::deleteArray)
        arrays.clear()
        buffers.toList().forEach { it.cleanup() }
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
        private var pending = 0L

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
                return pending == 0L || await(pending, false)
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
            if (target.memoryUsage == MemoryUsage.READBACK) {
                if (target.pending != 0L) deleteFence(target.pending)
                target.pending = fence()
            }
        }

        override fun download(offset: Int, bytes: Int): ByteArray {
            if (pending != 0L) check(await(pending, true)) { "Buffer fence timed out" }
            return transfers.read(id, offset, bytes)
        }

        override fun destroy() {
            checkOpen()
            if (pending != 0L) deleteFence(pending)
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
            readback = true
        )
    }
}
