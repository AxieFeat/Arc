package arc.graphics

/**
 * Range accessible to the kernel at the binding's index.
 */
class StorageBuffer(
    /**
     * Byte interval with [BufferUsage.STORAGE].
     */
    val range: BufferRange
) : ComputeResource {

    init {
        require(BufferUsage.STORAGE in range.buffer.usage && range.size > 0)
    }
}
