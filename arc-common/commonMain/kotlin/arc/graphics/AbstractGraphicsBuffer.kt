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

    private val initialized = InitializedByteRanges()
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
        require(initialized.contains(offset, offset + bytes)) {
            "Uninitialized buffer range at $offset ($bytes bytes)"
        }
    }

    protected fun mark(offset: Long, bytes: Long) {
        validate(offset, bytes)
        initialized.add(offset, offset + bytes)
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

    final override fun readInto(destination: ByteArray, sourceOffset: Long, destinationOffset: Int, bytes: Int) {
        validateReadInto(sourceOffset, destination, destinationOffset, bytes)
        if (bytes == 0) return
        require(sourceOffset <= Int.MAX_VALUE) { "Read offset exceeds this driver's address range: $sourceOffset" }
        downloadInto(sourceOffset.toInt(), destination, destinationOffset, bytes)
    }

    final override fun cleanup() {
        if (closed) return
        destroy()
        closed = true
    }

    protected abstract fun upload(data: PlatformBuffer, offset: Int, bytes: Int)
    protected abstract fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long)
    protected abstract fun download(offset: Int, bytes: Int): ByteArray
    /**
     * Download a validated nonempty source interval. Backends may fill the destination directly;
     * existing drivers use their allocating [download] implementation.
     */
    protected open fun downloadInto(offset: Int, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        download(offset, bytes).copyInto(destination, destinationOffset, endIndex = bytes)
    }

    protected abstract fun destroy()
}
