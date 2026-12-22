package arc.graphics

import arc.annotations.InternalApi
import arc.util.pattern.Cleanable
import com.ditchoom.buffer.PlatformBuffer

/**
 * All offsets and sizes are in bytes. Uploads read from the current input position without advancing it.
 * A readback buffer accepts copies only. Call [read] after submitting the frame to wait for completion.
 */
interface GraphicsBuffer : ContextResource, Cleanable {

    /**
     * Creating device. Copies across devices are forbidden.
     */
    val device: GraphicsDevice

    /**
     * Allocation capacity in bytes.
     */
    val size: Long

    /**
     * Access enabled for this allocation.
     */
    val usage: Set<BufferUsage>

    /**
     * Update pattern supplied at creation.
     */
    val memoryUsage: MemoryUsage

    /**
     * Poll for completion of the most recent readback without waiting.
     */
    val isReady: Boolean

    /**
     * Publish [bytes] active source bytes at [offset].
     *
     * @param data Bytes to upload to the buffer.
     * @param offset First byte in the buffer range.
     * @param bytes Number of bytes in the transfer.
     */
    fun write(data: PlatformBuffer, offset: Long = 0, bytes: Int = data.remaining())

    /**
     * Record a transfer. Overlapping ranges in the same allocation are invalid.
     *
     * @param destination Buffer receiving the copied bytes.
     * @param bytes Number of bytes in the transfer.
     * @param sourceOffset First byte to copy from the source.
     * @param destinationOffset First byte to write in the destination.
     */
    fun copyTo(destination: GraphicsBuffer, bytes: Long, sourceOffset: Long = 0, destinationOffset: Long = 0)

    /**
     * Wait for the submitted copy and return the selected initialized bytes.
     * Request explicit chunks for ranges larger than a single byte array.
     *
     * @param offset First byte in the buffer range.
     * @param bytes Number of bytes in the transfer.
     *
     * @return Copy of the requested bytes.
     */
    fun read(offset: Long = 0, bytes: Int = remainingByteCount(size, offset)): ByteArray

    /**
     * Wait for a submitted copy and write the requested bytes into caller-owned [destination].
     * Only the selected destination interval is modified. Invalid ranges fail before waiting or writing.
     * An empty request validates the source and destination, but never waits for GPU work.
     * If the native transfer itself fails, do not use the selected output bytes.
     * Implementations that only support [read] remain usable; their default path makes a temporary copy.
     *
     * @param destination Borrowed output array; the driver does not retain it.
     * @param sourceOffset First byte in this readback allocation.
     * @param destinationOffset First output byte to replace.
     * @param bytes Number of bytes to copy, by default all remaining space in [destination].
     */
    fun readInto(destination: ByteArray, sourceOffset: Long = 0, destinationOffset: Int = 0, bytes: Int = destination.size - destinationOffset) {
        validateReadInto(sourceOffset, destination, destinationOffset, bytes)
        if (bytes != 0) read(sourceOffset, bytes).copyInto(destination, destinationOffset, endIndex = bytes)
    }

    /**
     * Reject a closed allocation, an invalid range or a gap in its initialized data.
     *
     * @param offset First byte in the buffer range.
     * @param bytes Number of bytes in the transfer.
     */
    fun requireInitialized(offset: Long, bytes: Long)
}

/** Shared driver validation. No readiness query, wait or mutation of caller storage is performed. */
@InternalApi
fun GraphicsBuffer.validateReadInto(sourceOffset: Long, destination: ByteArray, destinationOffset: Int, bytes: Int) {
    require(bytes >= 0 && destinationOffset >= 0 && destinationOffset <= destination.size - bytes) {
        "Invalid destination offset $destinationOffset or length $bytes for ${destination.size} bytes"
    }
    require(sourceOffset >= 0L && sourceOffset <= size - bytes.toLong()) { "Invalid source offset $sourceOffset or length $bytes for $size bytes" }
    require(memoryUsage == MemoryUsage.READBACK) { "Read requires READBACK memory" }
    requireInitialized(sourceOffset, bytes.toLong())
}
