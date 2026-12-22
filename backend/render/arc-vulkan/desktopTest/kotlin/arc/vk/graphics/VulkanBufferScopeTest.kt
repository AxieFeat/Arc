package arc.vk.graphics

import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lwjgl.vulkan.KHRAccelerationStructure.VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR
import org.lwjgl.vulkan.VK10 as VK

class VulkanBufferScopeTest {

    @Test
    fun indirectVertexAndIndexConsumersAreCoveredWithoutShaderOrHostBarriers() {
        val scope = VulkanBufferScope.of(setOf(BufferUsage.VERTEX, BufferUsage.INDEX, BufferUsage.INDIRECT), MemoryUsage.STATIC)
        assertEquals(
            VK.VK_PIPELINE_STAGE_TRANSFER_BIT or VK.VK_PIPELINE_STAGE_VERTEX_INPUT_BIT or VK.VK_PIPELINE_STAGE_DRAW_INDIRECT_BIT,
            scope.stages
        )
        assertEquals(
            VK.VK_ACCESS_TRANSFER_WRITE_BIT or VK.VK_ACCESS_VERTEX_ATTRIBUTE_READ_BIT or VK.VK_ACCESS_INDEX_READ_BIT or
                    VK.VK_ACCESS_INDIRECT_COMMAND_READ_BIT,
            scope.access
        )
        assertEquals(VK.VK_ACCESS_TRANSFER_WRITE_BIT, scope.writes)
    }

    @Test
    fun shaderWritesAreVisibleToSubsequentCopies() {
        val scope = VulkanBufferScope.of(setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE), MemoryUsage.DYNAMIC)
        assertEquals(VK.VK_PIPELINE_STAGE_TRANSFER_BIT or VK.VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, scope.stages)
        assertEquals(VK.VK_ACCESS_TRANSFER_WRITE_BIT or VK.VK_ACCESS_SHADER_WRITE_BIT, scope.writes)
        assertEquals(scope.writes or VK.VK_ACCESS_TRANSFER_READ_BIT or VK.VK_ACCESS_SHADER_READ_BIT, scope.access)
    }

    @Test
    fun accelerationStructureBuildReadsGeometryAsShaderInput() {
        val scope = VulkanBufferScope.of(setOf(BufferUsage.ACCELERATION_STRUCTURE_INPUT), MemoryUsage.STATIC)
        assertEquals(VK.VK_PIPELINE_STAGE_TRANSFER_BIT or VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR, scope.stages)
        assertEquals(VK.VK_ACCESS_TRANSFER_WRITE_BIT or VK.VK_ACCESS_SHADER_READ_BIT, scope.access)
    }

    @Test
    fun readbackCopyIsVisibleToTheHost() {
        val scope = VulkanBufferScope.of(setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK)
        assertEquals(VK.VK_PIPELINE_STAGE_TRANSFER_BIT or VK.VK_PIPELINE_STAGE_HOST_BIT, scope.stages)
        assertEquals(VK.VK_ACCESS_TRANSFER_WRITE_BIT or VK.VK_ACCESS_HOST_READ_BIT, scope.access)
    }
}
