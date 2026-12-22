package arc.vk.graphics

import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import org.lwjgl.vulkan.KHRAccelerationStructure.VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR
import org.lwjgl.vulkan.VK10 as VK

/** Stages and access types that can consume or produce bytes in an Arc buffer. */
internal class VulkanBufferScope private constructor(val stages: Int, val access: Int) {

    val writes = access and (VK.VK_ACCESS_TRANSFER_WRITE_BIT or VK.VK_ACCESS_SHADER_WRITE_BIT)

    companion object {

        fun of(usage: Set<BufferUsage>, memoryUsage: MemoryUsage): VulkanBufferScope {
            // Even without public TRANSFER_DESTINATION usage, a device-local upload may use a staging copy.
            var stages = VK.VK_PIPELINE_STAGE_TRANSFER_BIT
            var access = VK.VK_ACCESS_TRANSFER_WRITE_BIT
            for (use in usage) {
                stages = stages or when (use) {
                    BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION -> VK.VK_PIPELINE_STAGE_TRANSFER_BIT
                    BufferUsage.VERTEX, BufferUsage.INDEX -> VK.VK_PIPELINE_STAGE_VERTEX_INPUT_BIT
                    BufferUsage.INDIRECT -> VK.VK_PIPELINE_STAGE_DRAW_INDIRECT_BIT
                    BufferUsage.ACCELERATION_STRUCTURE_INPUT -> VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR
                    // A storage buffer may be bound in graphics, compute or optional ray shader stages.
                    BufferUsage.UNIFORM, BufferUsage.STORAGE -> VK.VK_PIPELINE_STAGE_ALL_COMMANDS_BIT
                }
                access = access or when (use) {
                    BufferUsage.TRANSFER_SOURCE -> VK.VK_ACCESS_TRANSFER_READ_BIT
                    BufferUsage.TRANSFER_DESTINATION -> VK.VK_ACCESS_TRANSFER_WRITE_BIT
                    BufferUsage.VERTEX -> VK.VK_ACCESS_VERTEX_ATTRIBUTE_READ_BIT
                    BufferUsage.INDEX -> VK.VK_ACCESS_INDEX_READ_BIT
                    BufferUsage.INDIRECT -> VK.VK_ACCESS_INDIRECT_COMMAND_READ_BIT
                    BufferUsage.ACCELERATION_STRUCTURE_INPUT -> VK.VK_ACCESS_SHADER_READ_BIT
                    BufferUsage.UNIFORM -> VK.VK_ACCESS_UNIFORM_READ_BIT
                    BufferUsage.STORAGE -> VK.VK_ACCESS_SHADER_READ_BIT or VK.VK_ACCESS_SHADER_WRITE_BIT
                }
            }
            if (memoryUsage == MemoryUsage.READBACK) {
                stages = stages or VK.VK_PIPELINE_STAGE_HOST_BIT
                access = access or VK.VK_ACCESS_HOST_READ_BIT
            }
            return VulkanBufferScope(stages, access)
        }
    }
}
