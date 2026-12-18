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
    private var first = 0
    private var end = size
    private var lastUse = 0L

    init {
        device.track(this)
    }

    override fun update(data: PlatformBuffer) {
        checkOpen()
        require(data.remaining() <= size) { "Uniform update exceeds capacity $size" }
        val source = data.nioView()
        this.data.put(0, source, source.position(), source.remaining())
        first = 0
        end = maxOf(end, source.remaining())
    }

    override fun update(size: Int, data: PlatformBuffer.() -> Unit) = update(0, size, data)

    override fun update(offset: Int, size: Int, data: PlatformBuffer.() -> Unit) {
        checkOpen()
        require(size in 0..this.size && offset in 0..this.size - size) { "Uniform update exceeds capacity" }
        val view = this.data.slice(offset, size).order(ByteOrder.nativeOrder())
        DirectJvmBuffer(view).apply(data)
        first = minOf(first, offset)
        end = maxOf(end, offset + view.position())
    }

    fun useHandle(): Long {
        checkOpen()
        if (first < end) {
            val old = storage
            if (old == null || lastUse > device.completed) {
                storage = VulkanBuffer(device, size, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT)
                if (old != null) device.defer(old::cleanup)
                first = 0
                end = size
            }
            storage!!.write(data.slice(first, end - first), offset = first)
            first = size
            end = 0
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
