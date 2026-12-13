package arc.graphics

/**
 * Describes a resource that can be built again on a replacement device.
 * Retain CPU data or asset identifiers here. Never capture handles of the previous device.
 */
fun interface ResourceDescriptor<T : Any> {

    /**
     * Builds a complete value on the render thread. Register each allocation with [resources]
     * immediately so a later failure can release everything created so far.
     */
    fun create(context: RenderContext, resources: ResourceScope): T
}

/**
 * Owns the allocations of one resource generation.
 */
interface ResourceScope {

    /**
     * Transfers ownership and returns [resource]. Allocations close in reverse order.
     */
    fun <T : AutoCloseable> own(resource: T): T
}
