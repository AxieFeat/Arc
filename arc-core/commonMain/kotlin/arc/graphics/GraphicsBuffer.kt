package arc.graphics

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
     * Reject a closed allocation, an invalid range or a gap in its initialized data.
     *
     * @param offset First byte in the buffer range.
     * @param bytes Number of bytes in the transfer.
     */
    fun requireInitialized(offset: Long, bytes: Long)
}
