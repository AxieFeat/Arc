package arc.graphics

/**
 * Describes a resource that can be built again on a replacement device.
 * Retain CPU data or asset identifiers here. Never capture handles of the previous device.
 */
fun interface ResourceDescriptor<T : Any> {

    /**
     * Builds a complete value on the render thread. Register each allocation with [resources]
     * immediately so a later failure can release everything created so far.
     *
     * @param context Render context for the current device generation.
     * @param resources Scope owning resources allocated during construction.
     *
     * @return Value constructed for this device generation.
     */
    fun create(context: RenderContext, resources: ResourceScope): T
}
