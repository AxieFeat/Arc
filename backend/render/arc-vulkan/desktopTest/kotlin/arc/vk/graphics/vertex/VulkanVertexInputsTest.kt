package arc.vk.graphics.vertex

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32_SFLOAT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM

class VulkanVertexInputsTest {

    private val color = VulkanVertexLayout.Attribute(1, VK_FORMAT_R8G8B8A8_UNORM, 0)
    private val position = VulkanVertexLayout.Attribute(0, VK_FORMAT_R32G32B32_SFLOAT, 4, binding = 1)
    private val initial = VulkanVertexLayout.Binding(0, 4, false)
    private val selected = VulkanVertexLayout.Binding(1, 16, false)
    private val layout = VulkanVertexLayout(4, listOf(color, position), listOf(initial, selected))

    @Test
    fun projectsOnlyActiveInputs() {
        val inputs = VulkanVertexInputs(setOf(0))
        val active = inputs.resolve(layout)
        assertSame(active, inputs.resolve(layout.copy()))
        assertEquals(listOf(position), active.attributes)
        assertEquals(listOf(selected), active.bindings)
        assertEquals(selected.stride, active.stride)
        val unused = layout.copy(stride = 8, bindings = listOf(initial.copy(stride = 8), selected))
        assertEquals(active, inputs.resolve(unused))
        assertSame(layout, VulkanVertexInputs(setOf(0, 1)).resolve(layout))
        assertSame(VulkanVertexLayout.EMPTY, VulkanVertexInputs(emptySet()).resolve(layout))
        assertSame(VulkanVertexLayout.EMPTY, VulkanVertexInputs(setOf(3)).resolve(layout))
    }

    @Test
    fun preservesActiveDifferences() {
        val inputs = VulkanVertexInputs(setOf(0))
        val active = inputs.resolve(layout)
        fun input(attribute: VulkanVertexLayout.Attribute, binding: VulkanVertexLayout.Binding) =
            inputs.resolve(VulkanVertexLayout(binding.stride, listOf(attribute), listOf(binding)))
        assertNotEquals(active, input(position.copy(offset = 0), selected))
        assertNotEquals(active, input(position.copy(format = VK_FORMAT_R8G8B8A8_UNORM), selected))
        assertNotEquals(active, input(position, selected.copy(stride = 32)))
        assertNotEquals(active, input(position, selected.copy(instanced = true)))
        assertNotEquals(active, input(position.copy(binding = 0), selected.copy(index = 0)))
    }
}
