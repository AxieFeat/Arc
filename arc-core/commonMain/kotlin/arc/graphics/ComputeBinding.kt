package arc.graphics

/**
 * One binding, in descriptor order.
 */
data class ComputeBinding(
    /**
     * Direction of access.
     */
    val access: StorageAccess,
    /**
     * Select a storage image instead of a buffer.
     */
    val image: Boolean = false,
    /**
     * Read from a sampled texture with a sampler instead of storage.
     */
    val sampled: Boolean = false
) {

    init {
        require(!sampled || !image && access == StorageAccess.READ)
    }
}
