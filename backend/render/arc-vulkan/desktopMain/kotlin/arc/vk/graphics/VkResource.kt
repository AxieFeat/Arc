package arc.vk.graphics

import arc.graphics.ContextResource
import arc.util.pattern.Cleanable
import arc.vk.VkApplication

internal abstract class VkResource : ContextResource, Cleanable {

    protected val context = VkApplication.renderContext
    protected val device = context.gpu
    final override val resourceGeneration = context.resourceGeneration

    protected open val canRelease: Boolean get() = true
    private var closed = false

    init {
        device.checkThread()
    }

    fun checkOpen() {
        check(!closed) { "Resource is closed" }
        device.checkThread()
    }

    final override fun cleanup() {
        if (closed) return

        checkOpen()
        check(canRelease) { "Cannot close a resource during an active write" }
        closed = true
        device.release(this, ::destroy)
    }

    protected abstract fun destroy()
}
