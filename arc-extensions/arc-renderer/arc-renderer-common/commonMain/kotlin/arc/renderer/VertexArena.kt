package arc.renderer

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.DrawBuffer
import arc.graphics.GraphicsBuffer
import arc.graphics.GraphicsDevice
import arc.graphics.MemoryUsage
import arc.graphics.vertex.VertexBufferView

/**
 * Stable vertex slices for independently rebuilt sections. The arena outlives all of its leases.
 */
class VertexArena(private val device: GraphicsDevice, private val pageBytes: Int = DEFAULT_PAGE_BYTES) : AutoCloseable {

    private val pages = mutableListOf<Page>()
    private var closed = false
    val allocatedBytes get() = pages.sumOf { it.buffer.size }

    class Lease internal constructor(val vertices: VertexBufferView, private val release: () -> Unit) : AutoCloseable {

        private var closed = false

        override fun close() {
            if (closed) return
            vertices.cleanup()
            release()
            closed = true
        }
    }

    private class Page(val buffer: GraphicsBuffer) {

        private val holes = mutableListOf(0 until buffer.size.toInt())

        fun reserve(bytes: Int): Int? {
            val index = holes.indexOfFirst { it.last - it.first + 1 >= bytes }
            if (index < 0) return null
            val free = holes[index]
            if (free.last - free.first + 1 == bytes) holes.removeAt(index)
            else holes[index] = (free.first + bytes)..free.last
            return free.first
        }

        fun release(offset: Int, bytes: Int) {
            var start = offset
            var end = offset + bytes
            for (i in holes.indices.reversed()) {
                val hole = holes[i]
                if (hole.last + 1 == start) start = holes.removeAt(i).first
                else if (hole.first == end) end = holes.removeAt(i).last + 1
            }
            holes.add(start until end)
        }
    }

    private fun VertexBufferView.compatible(source: DrawBuffer) =
        size >= source.activeBytes && format == source.format && mode == source.mode

    fun upload(source: DrawBuffer, previous: Lease? = null): Lease? {
        check(!closed)
        val data = source.finish()
        val required = source.activeBytes
        if (required == 0) {
            previous?.close()
            return null
        }
        val old = previous?.vertices
        if (old != null && old.compatible(source)) {
            old.write(data, source.vertexCount)
            return previous
        }

        require(required <= Int.MAX_VALUE - (ALIGNMENT - 1))
        val bytes = (required + ALIGNMENT - 1) and -ALIGNMENT
        var offset = 0
        val page = pages.firstOrNull {
            offset = it.reserve(bytes) ?: return@firstOrNull false
            true
        } ?: run {
            val spec = BufferDescription(maxOf(bytes, pageBytes).toLong(), setOf(BufferUsage.VERTEX), MemoryUsage.DYNAMIC)
            Page(device.createBuffer(spec)).also {
                pages.add(it)
                offset = checkNotNull(it.reserve(bytes))
            }
        }

        val range = BufferRange(page.buffer, offset.toLong(), bytes.toLong())
        val view = VertexBufferView(range, source.format, source.mode)
        val next = Lease(view) { page.release(offset, bytes) }
        try {
            view.write(data, source.vertexCount)
        } catch (failure: Throwable) {
            next.close()
            throw failure
        }
        previous?.close()
        return next
    }

    override fun close() {
        pages.forEach { it.buffer.cleanup() }
        pages.clear()
        closed = true
    }

    companion object {

        private const val DEFAULT_PAGE_BYTES = 4 * 1024 * 1024
        private const val ALIGNMENT = 256
    }
}
