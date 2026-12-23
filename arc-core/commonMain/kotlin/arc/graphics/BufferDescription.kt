package arc.graphics

/**
 * Allocation request.
 * @property size Capacity in bytes.
 * @property usage Required access modes.
 * @property memoryUsage Expected access pattern.
 */
data class BufferDescription(
    val size: Long,
    val usage: Set<BufferUsage>,
    val memoryUsage: MemoryUsage = MemoryUsage.STATIC
)
