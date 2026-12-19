package arc.graphics

/**
 * Direction of resource access in a compute invocation.
 */
enum class StorageAccess {

    /**
     * Read previously initialized data.
     */
    READ,

    /**
     * Fully initialize the supplied range.
     */
    WRITE,

    /**
     * Modify previously initialized data.
     */
    READ_WRITE
}
