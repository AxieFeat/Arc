package arc.raytracing.vk

import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE

/** Reuse the last immutable descriptor set only within its owning frame. */
internal class RayDescriptorCache {

    private var serial = -1L
    private var scene = VK_NULL_HANDLE
    private var image = VK_NULL_HANDLE
    private var buffer = VK_NULL_HANDLE
    private var bytes = 0L
    private var set = VK_NULL_HANDLE

    fun find(serial: Long, scene: Long, image: Long, buffer: Long, bytes: Long): Long {
        if (this.serial != serial || this.scene != scene) return VK_NULL_HANDLE
        return if (this.image == image && this.buffer == buffer && this.bytes == bytes) set else VK_NULL_HANDLE
    }

    fun prepare(serial: Long, scene: Long, image: Long, buffer: Long, bytes: Long) {
        set = VK_NULL_HANDLE
        this.serial = serial
        this.scene = scene
        this.image = image
        this.buffer = buffer
        this.bytes = bytes
    }

    fun publish(set: Long) {
        this.set = set
    }
}
