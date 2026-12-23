package arc.graphics.vertex

import arc.Application
import arc.Arc.single
import arc.annotations.InternalApi
import arc.annotations.TypeFactory
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsDevice
import arc.graphics.MemoryUsage
import arc.util.checkedProduct
import arc.util.pattern.Cleanable

/**
 * Reuse CPU scratch space. An update publishes exactly one upload after the entire block succeeds.
 */
interface InstanceBuffer : Cleanable {

    /**
     * Writable instance storage.
     */
    val range: BufferRange

    /**
     * Format shared by all records.
     */
    val format: VertexFormat

    /**
     * Maximum number of records.
     */
    val capacity: Int

    /**
     * Number of published records.
     */
    val count: Int

    /**
     * Published byte count.
     */
    val activeBytes: Int

    /**
     * Replace the entire active list.
     *
     * @param block Writer that fills the selected instance records.
     */
    fun update(block: InstanceWriter.() -> Unit)

    /**
     * Replace exactly [count] records without changing the active list size.
     *
     * @param first Zero-based start of the active range.
     * @param count Number of elements in the active range.
     * @param block Writer that fills the selected instance records.
     */
    fun update(first: Int, count: Int, block: InstanceWriter.() -> Unit)

    /**
     * Verify a draw interval against the currently published records.
     *
     * @param first Zero-based start of the active range.
     * @param count Number of elements in the active range.
     */
    fun checkRange(first: Int, count: Int)

    /**
     * Use the initialized prefix written by a transfer or a compute kernel.
     *
     * @param count Number of elements in the active range.
     */
    fun publish(count: Int) {
        throw UnsupportedOperationException("External instance updates are unavailable")
    }

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(range: BufferRange, format: VertexFormat, capacity: Int, owned: Boolean): InstanceBuffer
    }

    companion object {

        /**
         * Allocate an owned vertex buffer and reusable upload scratch space.
         *
         * @param format Layout of one instance record.
         * @param capacity Maximum number of entries to reserve.
         * @param memoryUsage Expected access pattern for the underlying allocation.
         * @param device Graphics device that will own the allocation.
         *
         * @return Owned buffer with space for the requested number of instances.
         */
        fun create(
            format: VertexFormat,
            capacity: Int,
            memoryUsage: MemoryUsage = MemoryUsage.DYNAMIC,
            device: GraphicsDevice = Application.find().renderContext.device
        ): InstanceBuffer {
            require(capacity > 0 && format.nextOffset > 0)
            val bytes = checkedProduct(capacity, format.nextOffset)
            val buffer = device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.VERTEX), memoryUsage))
            try {
                return single<Factory>().create(BufferRange(buffer), format, capacity, true)
            } catch (failure: Throwable) {
                buffer.cleanup()
                throw failure
            }
        }

        /**
         * Borrow a writable vertex slice with a fixed capacity.
         *
         * @param range Existing buffer region to borrow.
         * @param format Layout of one instance record.
         * @param capacity Maximum number of entries to reserve.
         *
         * @return Instance buffer borrowing the selected range.
         */
        fun view(range: BufferRange, format: VertexFormat, capacity: Int): InstanceBuffer {
            require(BufferUsage.VERTEX in range.buffer.usage && capacity > 0 && format.nextOffset > 0)
            require(capacity.toLong() * format.nextOffset <= range.size)
            return single<Factory>().create(range, format, capacity, false)
        }
    }
}
