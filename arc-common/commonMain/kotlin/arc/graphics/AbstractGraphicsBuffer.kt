package arc.graphics

import com.ditchoom.buffer.PlatformBuffer

/**
 * Track disjoint initialized spans. Writing the end of a buffer does not make the preceding gap drawable.
 */
abstract class AbstractGraphicsBuffer(
    final override val device: AbstractGraphicsDevice,
    description: BufferDescription
) : GraphicsBuffer {

    final override val resourceGeneration = device.resourceGeneration
    final override val size = description.size
    final override val usage = description.usage
    final override val memoryUsage = description.memoryUsage

    private val spans = mutableListOf<LongRange>()
    private var closed = false

    protected fun checkOpen() {
        check(!closed) { "Graphics buffer is closed" }
        device.checkCurrent()
    }

    private fun validate(offset: Long, bytes: Long) {
        checkOpen()
        require(offset >= 0 && bytes >= 0 && offset <= size - bytes) { "Invalid offset $offset or length $bytes for $size bytes" }
    }

    final override fun requireInitialized(offset: Long, bytes: Long) {
        validate(offset, bytes)
        require(bytes == 0L || spans.any { offset >= it.first && offset + bytes - 1 <= it.last }) {
            "Uninitialized buffer range at $offset ($bytes bytes)"
        }
    }

    protected fun mark(offset: Long, bytes: Long) {
        validate(offset, bytes)
        var start = offset
        var end = offset + bytes
        for (i in spans.indices.reversed()) {
            val span = spans[i]
            if (start >= span.first && end <= span.last + 1) return
            if (start > span.last + 1 || end < span.first) continue

            start = minOf(start, span.first)
            end = maxOf(end, span.last + 1)
            spans.removeAt(i)
        }
        spans.add(start until end)
    }

    final override fun write(data: PlatformBuffer, offset: Long, bytes: Int) {
        validate(offset, bytes.toLong())
        require(memoryUsage != MemoryUsage.READBACK) { "Cannot upload to READBACK" }
        require(bytes <= data.remaining()) { "Upload exceeds the active input bytes" }
        if (bytes == 0) return

        upload(data, offset.toInt(), bytes)
        mark(offset, bytes.toLong())
        device.statistics.recordUpload(bytes)
    }

    final override fun copyTo(destination: GraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
        require(destination is AbstractGraphicsBuffer && destination.device === device) { "Different graphics device" }
        require(BufferUsage.TRANSFER_SOURCE in usage && BufferUsage.TRANSFER_DESTINATION in destination.usage) {
            "Copy requires TRANSFER_SOURCE and TRANSFER_DESTINATION"
        }
        requireInitialized(sourceOffset, bytes)
        destination.validate(destinationOffset, bytes)
        if (bytes == 0L) return
        require(destination !== this || sourceOffset + bytes <= destinationOffset || destinationOffset + bytes <= sourceOffset) {
            "Overlapping buffer copy"
        }

        transfer(destination, bytes, sourceOffset, destinationOffset)
        destination.mark(destinationOffset, bytes)
    }

    final override fun read(offset: Long, bytes: Int): ByteArray {
        require(memoryUsage == MemoryUsage.READBACK) { "Read requires READBACK memory" }
        requireInitialized(offset, bytes.toLong())
        return if (bytes == 0) byteArrayOf() else download(offset.toInt(), bytes)
    }

    final override fun cleanup() {
        if (closed) return
        destroy()
        closed = true
    }

    protected abstract fun upload(data: PlatformBuffer, offset: Int, bytes: Int)
    protected abstract fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long)
    protected abstract fun download(offset: Int, bytes: Int): ByteArray
    protected abstract fun destroy()
}
