package arc.vk.shader

import arc.util.pattern.Cleanable
import arc.vk.device.VulkanBuffer
import arc.vk.device.VulkanDevice
import arc.vk.graphics.VkRenderContext
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
import org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER
import org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC
import org.lwjgl.vulkan.VK10.VK_ERROR_FRAGMENTED_POOL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS
import org.lwjgl.vulkan.VK10.vkAllocateDescriptorSets
import org.lwjgl.vulkan.VK10.vkCmdBindDescriptorSets
import org.lwjgl.vulkan.VK10.vkCmdPushConstants
import org.lwjgl.vulkan.VK10.vkCreateDescriptorPool
import org.lwjgl.vulkan.VK10.vkDestroyDescriptorPool
import org.lwjgl.vulkan.VK10.vkResetDescriptorPool
import org.lwjgl.vulkan.VK10.vkUpdateDescriptorSets
import org.lwjgl.vulkan.VK11.VK_ERROR_OUT_OF_POOL_MEMORY
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo
import org.lwjgl.vulkan.VkDescriptorPoolSize
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo
import org.lwjgl.vulkan.VkWriteDescriptorSet

/**
 * Frame-local descriptor sets and aligned uniform slices. Nothing in a submitted frame
 * is overwritten before its fence signals.
 */
internal class VulkanDescriptors(private val device: VulkanDevice) : Cleanable {

    private val pools = mutableListOf<Long>()
    private val pages = mutableListOf<VulkanBuffer>()
    private val sets = mutableMapOf<Bindings, Long>()
    private val alignment = device.physical.limits.minUniformBufferOffsetAlignment().toInt()
    private var poolIndex = 0
    private var pageIndex = 0
    private var offset = 0
    private var lookup = Bindings(0)

    fun bind(context: VkRenderContext, program: VulkanProgram, stack: MemoryStack) {
        val command = context.frame.command
        if (program.source.push) vkCmdPushConstants(command, program.layout, program.stages, 0, program.values!!)
        if (program.descriptors == VK_NULL_HANDLE) return

        val samplers = program.units.size
        val blocks = program.blocks.size
        val count = samplers + blocks + program.storage.size + if (program.source.dynamic) 1 else 0
        if (lookup.data.size != count * 2 + 1) lookup = Bindings(count)
        val key = lookup.data
        key[0] = program.descriptors

        for (i in 0 until samplers) {
            val unit = program.units[i]
            val texture = context.texture(unit)
            val image = texture.prepare()
            val sampler = context.sampler(unit, texture)
            key[1 + i * 2] = image.sampleView
            key[2 + i * 2] = sampler.handle
        }

        for (i in 0 until blocks) {
            val buffer = program.blocks[i] ?: context.uniformBuffer ?: error("Missing uniform block ${program.source.blocks.keys.elementAt(i)}")
            key[1 + (samplers + i) * 2] = buffer.useHandle()
            key[2 + (samplers + i) * 2] = buffer.size.toLong()
        }

        for (i in program.storage.indices) {
            val buffer = program.storage[i] ?: error("Missing storage block ${program.source.buffers.keys.elementAt(i)}")
            buffer.requireInitialized(0, buffer.size)
            key[1 + (samplers + blocks + i) * 2] = buffer.useHandle()
            key[2 + (samplers + blocks + i) * 2] = buffer.size
        }

        val offsets = if (program.source.dynamic) {
            stack.ints(writeUniforms(program, key))
        } else null

        val set = sets[lookup] ?: run {
            val allocated = allocate(stack, program.descriptors)
            update(stack, allocated, program, key)
            sets[lookup] = allocated
            lookup = Bindings(count)
            allocated
        }

        vkCmdBindDescriptorSets(command, VK_PIPELINE_BIND_POINT_GRAPHICS, program.layout, 0, stack.longs(set), offsets)
    }

    private fun writeUniforms(program: VulkanProgram, key: LongArray): Int {
        val size = program.source.size
        if (pageIndex < pages.size && offset + size > pages[pageIndex].size) {
            pages[pageIndex++].flush(offset)
            offset = 0
        }
        if (pageIndex == pages.size) {
            pages.add(VulkanBuffer(device, maxOf(PAGE_SIZE, size), VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT))
        }
        val page = pages[pageIndex]
        val start = offset
        page.mapped.put(start, program.values!!, 0, size)
        offset = (start + size + alignment - 1) and -alignment
        key[key.lastIndex - 1] = page.handle
        key[key.lastIndex] = size.toLong()
        return start
    }

    fun allocate(stack: MemoryStack, layout: Long): Long {
        val info = VkDescriptorSetAllocateInfo.calloc(stack).`sType$Default`().pSetLayouts(stack.longs(layout))
        val result = stack.mallocLong(1)

        while (true) {
            val fresh = poolIndex == pools.size
            if (fresh) pools.add(createPool(stack))

            info.descriptorPool(pools[poolIndex])
            val status = vkAllocateDescriptorSets(device.handle, info, result)
            if (!fresh && (status == VK_ERROR_OUT_OF_POOL_MEMORY || status == VK_ERROR_FRAGMENTED_POOL)) {
                poolIndex++
                continue
            }
            vkCheck(status, "Allocate descriptor set")
            return result[0]
        }
    }

    private fun createPool(stack: MemoryStack): Long {
        val rays = device.physical.rays.enabled
        val sizes = VkDescriptorPoolSize.calloc(if (rays) 6 else 5, stack)
        sizes[0].set(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, SET_COUNT)
        sizes[1].set(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, SET_COUNT)
        sizes[2].set(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, SET_COUNT)
        sizes[3].set(org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, SET_COUNT)
        sizes[4].set(org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, SET_COUNT)
        if (rays) sizes[sizes.limit() - 1].set(org.lwjgl.vulkan.KHRAccelerationStructure.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR, SET_COUNT)

        val info = VkDescriptorPoolCreateInfo.calloc(stack).`sType$Default`()
            .maxSets(SET_COUNT)
            .pPoolSizes(sizes)
        val result = stack.mallocLong(1)
        vkCheck(vkCreateDescriptorPool(device.handle, info, null, result), "Create descriptor pool")
        return result[0]
    }

    private fun update(stack: MemoryStack, set: Long, program: VulkanProgram, key: LongArray) {
        val samplers = program.units.size
        val blocks = program.blocks.size
        val count = key.size / 2
        val writes = VkWriteDescriptorSet.calloc(count, stack)
        for (i in 0 until count) {
            val write = writes[i].`sType$Default`().dstSet(set).dstBinding(i).descriptorCount(1)
            val handle = key[1 + i * 2]
            val value = key[2 + i * 2]

            if (i < samplers) {
                val info = VkDescriptorImageInfo.calloc(1, stack)
                    .imageView(handle)
                    .sampler(value)
                    .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                write.descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).pImageInfo(info)
            } else {
                val type = when {
                    i < samplers + blocks -> VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER
                    i < samplers + blocks + program.storage.size -> org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER
                    else -> VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC
                }
                val info = VkDescriptorBufferInfo.calloc(1, stack).buffer(handle).range(value)
                write.descriptorType(type).pBufferInfo(info)
            }
        }
        vkUpdateDescriptorSets(device.handle, writes, null)
    }

    fun flush() {
        if (offset > 0) pages[pageIndex].flush(offset)
    }

    fun reset() {
        sets.clear()
        for (i in 0..minOf(poolIndex, pools.lastIndex)) {
            vkCheck(vkResetDescriptorPool(device.handle, pools[i], 0), "Reset descriptor pool")
        }
        poolIndex = 0
        pageIndex = 0
        offset = 0
    }

    override fun cleanup() {
        pools.forEach { vkDestroyDescriptorPool(device.handle, it, null) }
        pages.forEach { it.cleanup() }
    }

    private class Bindings(count: Int) {

        val data = LongArray(count * 2 + 1)

        override fun hashCode() = data.contentHashCode()

        override fun equals(other: Any?) = other is Bindings && data.contentEquals(other.data)
    }

    companion object {

        private const val PAGE_SIZE = 1024 * 1024
        private const val SET_COUNT = 256
    }
}
