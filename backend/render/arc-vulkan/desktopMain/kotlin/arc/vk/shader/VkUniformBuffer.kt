package arc.vk.shader

import arc.buffer.nioView
import arc.shader.UniformBuffer
import arc.vk.device.VulkanBuffer
import arc.vk.graphics.VkResource
import arc.vk.util.VkUtils.asLimit
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT

internal class VkUniformBuffer(override val size: Int) : VkResource(), UniformBuffer {

    private val data = MemoryUtil.memCalloc(size.also {
        require(it in 1..device.physical.limits.maxUniformBufferRange().asLimit()) { "Invalid uniform buffer size $it" }
    })
    private var writer: UniformWriteStaging? = null
    private var storage: VulkanBuffer? = null
    private var lastUse = 0L

    override val canRelease get() = writer?.writing != true

    init {
        device.track(this)
    }

    override fun update(data: PlatformBuffer) {
        checkOpen()
        writer?.checkIdle()
        require(data.remaining() <= size) { "Uniform update exceeds capacity $size" }
        staging().copy(data.nioView())
    }

    override fun update(size: Int, data: PlatformBuffer.() -> Unit) = update(0, size, data)

    override fun update(offset: Int, size: Int, data: PlatformBuffer.() -> Unit) {
        checkOpen()
        staging().write(offset, size, data)
    }

    private fun staging(): UniformWriteStaging = writer ?: UniformWriteStaging(data).also { writer = it }

    fun useHandle(): Long {
        checkOpen()
        val changes = writer
        val old = storage
        if (old == null || changes?.dirty == true) {
            if (old == null || lastUse > device.completed) {
                publishFull(old)
            } else {
                val start = checkNotNull(changes).first
                old.write(data.slice(start, changes.end - start), offset = start)
            }
            changes?.markPublished()
        }
        lastUse = device.serial
        return checkNotNull(storage).handle
    }

    private fun publishFull(old: VulkanBuffer?) {
        val replacement = VulkanBuffer(device, size, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT)
        try {
            replacement.write(data)
        } catch (failure: Throwable) {
            replacement.cleanup()
            throw failure
        }
        storage = replacement
        if (old != null) device.defer(old::cleanup)
    }

    override fun bind() {
        checkOpen()
        context.uniformBuffer = this
    }

    override fun unbind() {
        checkOpen()
        context.uniformBuffer = null
    }

    override fun destroy() {
        writer = null
        storage?.cleanup()
        MemoryUtil.memFree(data)
    }

    object Factory : UniformBuffer.Factory {

        override fun create(size: Int): UniformBuffer = VkUniformBuffer(size)
    }
}
