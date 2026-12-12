package arc.vk.shader

import arc.buffer.nioView
import arc.shader.UniformBuffer
import arc.vk.device.VulkanBuffer
import arc.vk.graphics.VkResource
import arc.vk.util.VkUtils.asLimit
import com.ditchoom.buffer.DirectJvmBuffer
import com.ditchoom.buffer.PlatformBuffer
import java.nio.ByteOrder
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT

internal class VkUniformBuffer(override val size: Int) : VkResource(), UniformBuffer {

    private val data = MemoryUtil.memCalloc(size.also {
        require(it in 1..device.physical.limits.maxUniformBufferRange().asLimit()) { "Invalid uniform buffer size $it" }
    })
    private var storage: VulkanBuffer? = null
    private var dirty = true
    private var lastUse = 0L

    init {
        device.track(this)
    }

    override fun update(data: PlatformBuffer) {
        checkOpen()
        require(data.remaining() <= size) { "Uniform update exceeds capacity $size" }
        val source = data.nioView()
        this.data.put(0, source, source.position(), source.remaining())
        dirty = true
    }

    override fun update(size: Int, data: PlatformBuffer.() -> Unit) {
        checkOpen()
        require(size in 0..this.size) { "Uniform update exceeds capacity" }
        val view = this.data.slice(0, size).order(ByteOrder.nativeOrder())
        dirty = true
        DirectJvmBuffer(view).apply(data)
    }

    fun useHandle(): Long {
        checkOpen()
        if (dirty) {
            val old = storage
            if (old == null || lastUse > device.completed) {
                storage = VulkanBuffer(device, size, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT)
                if (old != null) device.defer(old::cleanup)
            }
            storage!!.write(data)
            dirty = false
        }
        lastUse = device.serial
        return storage!!.handle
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
        storage?.cleanup()
        MemoryUtil.memFree(data)
    }

    object Factory : UniformBuffer.Factory {

        override fun create(size: Int): UniformBuffer = VkUniformBuffer(size)
    }
}
