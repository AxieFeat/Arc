package arc.graphics

/**
 * Expected update pattern. Physical placement is selected by the driver.
 */
enum class MemoryUsage {

    /**
     * Infrequent uploads, repeated GPU reads.
     */
    STATIC,

    /**
     * Mutable data with partial updates.
     */
    DYNAMIC,

    /**
     * Frequent replacement of the full allocation.
     */
    STREAM,

    /**
     * Device writes followed by synchronized CPU reads.
     */
    READBACK
}
