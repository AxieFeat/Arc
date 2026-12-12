package arc.vk.graphics

import arc.graphics.ContextResource
import arc.util.pattern.Cleanable
import arc.vk.VkApplication

internal abstract class VkResource : ContextResource, Cleanable {

    protected val context = VkApplication.renderContext
    protected val device = context.device
    final override val resourceGeneration = context.resourceGeneration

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
        closed = true
        device.release(this, ::destroy)
    }

    protected abstract fun destroy()
}
