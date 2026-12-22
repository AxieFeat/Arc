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
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkWriteDescriptorSet

/** Verify compute constants and destinations across pipeline switches, graphics pushes and foreign Vulkan commands. */
internal object VulkanComputeSwitchChecks {

    private const val WORD = Int.SIZE_BYTES
    private const val FRAMES = 3
    private const val SAMPLES = 10
    private const val REPEATS = 4
    private const val INITIAL_SECOND = 17
    private const val REPLACEMENT_SECOND = 0x76543210
    private const val VERTEX = """
        in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val FRAGMENT = """
        uniform float shade;
        out vec4 color;
        void main() { color = vec4(shade); }
    """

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
            val usage = setOf(BufferUsage.TRANSFER_DESTINATION)
            device.createBuffer(BufferDescription(FRAMES.toLong() * SAMPLES * WORD, usage, MemoryUsage.READBACK))
        }
        private val words = intArrayOf(Int.MIN_VALUE, INITIAL_SECOND)
        private val expected = IntArray(FRAMES * SAMPLES)
        private var samples = 0
        private val graphics = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
        private val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
        private val section = MeshSection(0, mesh.count)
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
                layout(push_constant) uniform Params { uint firstWord; uint secondWord; };
                void main() { word = (firstWord ^ secondWord) + ${increment}u; }
            """.trimIndent()
            return device.createComputePipeline(kernel, listOf(ComputeBinding(StorageAccess.WRITE)), words.size)
        }

        fun run() {
            repeat(FRAMES) {
                context.beginFrame()
                try {
                    recordFrame()
                } finally {
                    context.endFrame()
                }
            }
            val actual = IntArray(expected.size)
            ByteBuffer.wrap(read.read()).order(ByteOrder.nativeOrder()).asIntBuffer().get(actual)
            assertArrayEquals(expected, actual)
        }

        private fun recordFrame() {
            record(first, output)
            words[1] = REPLACEMENT_SECOND
            record(first, output)
            words[1] = INITIAL_SECOND
            record(first, output)
            record(second, output)
            record(first, output)
            words[0] = Int.MAX_VALUE
            record(first, other)
            words[0] = Int.MIN_VALUE
            record(first, other)
            record(first, output)
            foreign?.bind(other)
            record(first, output)
            graphics.bind()
            graphics.setUniform("shade", 1f)
            context.drawer.draw(mesh, section)
            record(first, output)
        }

        private fun record(pipeline: ComputePipeline, buffer: GraphicsBuffer) {
            val identical = words.copyOf()
            val resources = listOf(StorageBuffer(BufferRange(buffer)))
            repeat(REPEATS) { index ->
                pipeline.dispatch(resources, 1, constants = if (index % 2 == 0) words else identical)
            }
            buffer.copyTo(read, WORD.toLong(), destinationOffset = samples.toLong() * WORD)
            expected[samples++] = (words[0] xor words[1]) + if (pipeline === first) 1 else 2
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
                    val range = VkPushConstantRange.calloc(1, stack).stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT).size(2 * WORD)
                    val layout = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`()
                        .pSetLayouts(stack.longs(descriptorLayout))
                        .pPushConstantRanges(range)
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
                val command = api.command
                VK.vkCmdBindDescriptorSets(command, VK.VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, stack.longs(set), null)
                VK.vkCmdPushConstants(command, pipelineLayout, VK.VK_SHADER_STAGE_COMPUTE_BIT, 0, stack.ints(0, 0))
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
