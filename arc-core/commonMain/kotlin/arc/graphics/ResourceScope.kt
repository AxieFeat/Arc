package arc.graphics

/**
 * Owns the allocations of one resource generation.
 */
interface ResourceScope {

    /**
     * Transfers ownership and returns [resource]. Allocations close in reverse order.
     *
     * @param T Resource type to register.
     * @param resource Resource whose lifetime is transferred to this scope.
     *
     * @return Same resource registered for cleanup by this scope.
     */
    fun <T : AutoCloseable> own(resource: T): T
}
