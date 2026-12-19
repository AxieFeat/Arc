package arc.vk.graphics

import arc.graphics.DrawerMode
import arc.vk.graphics.vertex.VulkanVertexLayout

internal data class VulkanPipelineKey(
    val pass: VulkanPass,
    val vertices: VulkanVertexLayout,
    val mode: DrawerMode,
    val state: VulkanState
)
