package arc.vk

import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.ComputePipeline
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkWriteDescriptorSet

/** Switching programs and a foreign descriptor set must not redirect later writes. */
internal object VulkanComputeSwitchChecks {

    private const val WORD = Int.SIZE_BYTES
    private const val SAMPLES = 6

    fun verify(context: RenderContext) {
        if (!context.capabilities.compute) return
        DriverLifetime().use { lifetime ->
            val recording = Recording(context, lifetime)
            recording.run()
        }
    }

    private class Recording(private val context: RenderContext, lifetime: DriverLifetime) {

        private val device = context.device
        private val output = lifetime.acquire { newOutput() }
        private val other = lifetime.acquire { newOutput() }
        private val read = lifetime.acquire {
            device.createBuffer(BufferDescription(SAMPLES.toLong() * WORD, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        }
        private val first = lifetime.acquire { pipeline(1) }
        private val second = lifetime.acquire { pipeline(2) }
        private val foreign = if (device.capabilities.accelerationStructures) {
            lifetime.acquire { ForeignSet(VulkanAccess(device, 1)) }
        } else null

        private fun newOutput(): GraphicsBuffer {
            return device.createBuffer(BufferDescription(WORD.toLong(), setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
        }

        private fun pipeline(increment: Int): ComputePipeline {
            val kernel = """
                #version 450
                layout(local_size_x = 1) in;
                layout(std430, binding = 0) writeonly buffer Result { uint word; };
                layout(push_constant) uniform Params { uint inputValue; };
                void main() { word = inputValue + ${increment}u; }
            """.trimIndent()
            return device.createComputePipeline(kernel, listOf(ComputeBinding(StorageAccess.WRITE)), 1)
        }

        fun run() {
            context.beginFrame()
            try {
                record(first, output, 0)
                record(second, output, 1)
                record(first, output, 2)
                record(first, other, 3)
                record(first, output, 4)
                foreign?.bind(other)
                record(first, output, SAMPLES - 1)
            } finally {
                context.endFrame()
            }
            val expected = ByteArray(SAMPLES * WORD)
            for (index in 0 until SAMPLES) {
                expected[index * WORD] = (index + if (index == 1) 2 else 1).toByte()
            }
            assertArrayEquals(expected, read.read())
        }

        private fun record(pipeline: ComputePipeline, buffer: GraphicsBuffer, index: Int) {
            pipeline.dispatch(listOf(StorageBuffer(BufferRange(buffer))), 1, constants = intArrayOf(index))
            buffer.copyTo(read, WORD.toLong(), destinationOffset = index.toLong() * WORD)
        }
    }

    private class ForeignSet(private val api: VulkanAccess) : AutoCloseable {

        private val descriptorLayout: Long
        private val pipelineLayout: Long

        init {
            MemoryStack.stackPush().use { stack ->
                val result = stack.mallocLong(1)
                val entry = VkDescriptorSetLayoutBinding.calloc(1, stack).binding(0)
                    .descriptorCount(1)
                    .descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT)
                val info = VkDescriptorSetLayoutCreateInfo.calloc(stack).`sType$Default`().pBindings(entry)
                check(VK.vkCreateDescriptorSetLayout(api.handle, info, null, result) == VK.VK_SUCCESS)
                descriptorLayout = result[0]
                try {
                    val layout = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`().pSetLayouts(stack.longs(descriptorLayout))
                    check(VK.vkCreatePipelineLayout(api.handle, layout, null, result) == VK.VK_SUCCESS)
                    pipelineLayout = result[0]
                } catch (failure: Throwable) {
                    VK.vkDestroyDescriptorSetLayout(api.handle, descriptorLayout, null)
                    throw failure
                }
            }
        }

        fun bind(other: GraphicsBuffer) {
            MemoryStack.stackPush().use { stack ->
                val set = api.descriptorSet(stack, descriptorLayout)
                val info = VkDescriptorBufferInfo.calloc(1, stack).buffer(api.storage(other)).range(WORD.toLong())
                val write = VkWriteDescriptorSet.calloc(1, stack).`sType$Default`().dstSet(set).dstBinding(0).descriptorCount(1)
                    .descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .pBufferInfo(info)
                VK.vkUpdateDescriptorSets(api.handle, write, null)
                VK.vkCmdBindDescriptorSets(api.command, VK.VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null)
            }
        }

        override fun close() {
            api.retire {
                VK.vkDestroyPipelineLayout(api.handle, pipelineLayout, null)
                VK.vkDestroyDescriptorSetLayout(api.handle, descriptorLayout, null)
            }
        }
    }
}
