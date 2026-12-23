package arc.vk.graphics.vertex

import arc.buffer.nioView
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.vk.device.VulkanBuffer
import arc.vk.graphics.VkResource
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT

internal class VkVertexBuffer(
    override val mode: DrawerMode,
    override val format: VertexFormat,
    buffer: PlatformBuffer,
    vertices: Int
) : VkResource(), VertexArrayBuffer {

    private var storage: VulkanBuffer? = null
    private var lastUse = 0L

    val layout = VulkanVertexLayout(format, context.capabilities.geometry)
    override var vertices = 0
        private set
    override val size: Int get() = storage?.size ?: 0

    init {
        write(buffer, vertices)
        device.track(this)
    }

    override fun write(buffer: PlatformBuffer, vertices: Int) {
        checkOpen()
        require(vertices >= 0 && format.nextOffset == layout.stride) { "Invalid vertex count or modified format" }
        val bytes = Math.multiplyExact(vertices, layout.stride)
        require(bytes <= buffer.remaining()) { "Vertex data requires $bytes initialized bytes" }

        if (bytes > 0) {
            val data = buffer.nioView()
            val old = storage
            if (old == null || bytes > size || lastUse > device.completed) {
                // A draw recorded earlier in this frame must still see the old bytes.
                val capacity = if (bytes > size) maxOf(bytes, (size * 2L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) else size
                val replacement = VulkanBuffer(device, capacity, VK_BUFFER_USAGE_VERTEX_BUFFER_BIT)
                try {
                    replacement.write(data, bytes)
                } catch (failure: Throwable) {
                    replacement.cleanup()
                    throw failure
                }
                if (old != null) device.defer(old::cleanup)
                storage = replacement
                lastUse = 0
            } else {
                old.write(data, bytes)
            }
        }
        this.vertices = vertices
    }

    fun useHandle(): Long {
        checkOpen()
        lastUse = device.serial
        return checkNotNull(storage).handle
    }

    override fun bind() {
        checkOpen()
        context.vertexBuffer = this
    }

    override fun unbind() {
        checkOpen()
        context.vertexBuffer = null
    }

    override fun destroy() {
        storage?.cleanup()
    }

    object Factory : VertexBuffer.Factory, VertexArrayBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexArrayBuffer {
            return VkVertexBuffer(mode, format, buffer, vertices)
        }
    }
}
