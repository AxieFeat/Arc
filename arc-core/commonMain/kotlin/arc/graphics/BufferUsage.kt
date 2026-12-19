package arc.graphics

/**
 * Access requested at allocation. Unsupported combinations fail before allocation.
 */
enum class BufferUsage {

    /**
     * Read a vertex or instance stream.
     */
    VERTEX,

    /**
     * Read unsigned indices.
     */
    INDEX,

    /**
     * Read uniform data.
     */
    UNIFORM,

    /**
     * Access shader storage.
     */
    STORAGE,

    /**
     * Read indirect command arguments.
     */
    INDIRECT,

    /**
     * Copy bytes from this buffer.
     */
    TRANSFER_SOURCE,

    /**
     * Copy bytes into this buffer.
     */
    TRANSFER_DESTINATION,

    /**
     * Use as input to acceleration structure construction.
     */
    ACCELERATION_STRUCTURE_INPUT
}
