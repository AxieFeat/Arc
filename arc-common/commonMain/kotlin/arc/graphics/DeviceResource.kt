package arc.graphics

/**
 * Lazily builds one value for the current device. Surface changes preserve the value.
 * Use and close on the render thread. The owner must close this holder before leaving the scene.
 */
class DeviceResource<T : Any>(private val descriptor: ResourceDescriptor<T>) : AutoCloseable {

    private var owner: RenderContext? = null
    private var generation = 0L
    private var value: T? = null
    private var resources: Allocations? = null
    private var building = false
    private var closed = false

    /**
     * Returns a borrowed value. A failed build never publishes a partially initialized resource.
     *
     * @param context Render context for the current device generation.
     *
     * @return Borrowed value for the current device generation.
     */
    fun get(context: RenderContext): T {
        check(!closed) { "Device resource is closed" }
        check(!building) { "Recursive device resource creation" }
        val current = context.resourceGeneration
        if (owner === context && generation == current) return checkNotNull(value)

        val pending = Allocations()
        building = true
        try {
            release()
            check(!closed) { "Device resource was closed during release" }
            val created = descriptor.create(context, pending)
            check(!closed && context.resourceGeneration == current) { "Device changed during resource creation" }
            resources = pending
            owner = context
            generation = current
            value = created
            return created
        } catch (failure: Throwable) {
            pending.release(failure)
            throw failure
        } finally {
            building = false
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        release()
    }

    private fun release() {
        owner = null
        value = null
        val old = resources
        resources = null
        old?.release()
    }

    private class Allocations : ResourceScope {

        private val owned = mutableListOf<AutoCloseable>()

        override fun <T : AutoCloseable> own(resource: T): T {
            owned.add(resource)
            return resource
        }

        fun release(cause: Throwable? = null) {
            var failure = cause
            for (index in owned.indices.reversed()) {
                try {
                    owned[index].close()
                } catch (error: Throwable) {
                    if (failure == null) failure = error else failure.addSuppressed(error)
                }
            }
            owned.clear()
            if (cause == null && failure != null) throw failure
        }
    }
}
