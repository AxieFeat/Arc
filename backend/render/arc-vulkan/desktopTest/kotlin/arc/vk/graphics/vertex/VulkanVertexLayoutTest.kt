package arc.vk.graphics.vertex

import arc.ArcObjectProvider
import arc.graphics.GeometryCapabilities
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_SNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8_SNORM

class VulkanVertexLayoutTest {

    private val limits = GeometryCapabilities(maxVertexBindings = 1, maxVertexAttributes = 16, maxVertexStride = 32, maxAttributeOffset = 16)

    @BeforeEach
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun legacyAndMultiStreamPathsFetchTheSameNormalWidth() {
        val format = VertexFormat.builder().add(VertexFormatElement.NORMAL).add(VertexFormatElement.PADDING).build()
        assertFormat(format, VK_FORMAT_R8G8B8A8_SNORM)

        val gap = object : VertexFormat by format {
            override val nextOffset = 8
            override fun getOffset(index: Int) = if (index == 1) 4 else 0
        }
        assertFormat(gap, VK_FORMAT_R8G8B8_SNORM)

        val outside = object : VertexFormat by format {
            override val nextOffset = 3
        }
        assertFormat(outside, VK_FORMAT_R8G8B8_SNORM)
    }

    private fun assertFormat(format: VertexFormat, expected: Int) {
        val legacy = VulkanVertexLayout(format, limits)
        assertEquals(VulkanVertexLayout(VertexLayout(listOf(VertexBinding(format)))), legacy)
        assertEquals(expected, legacy.attributes.single().format)
    }

    @Test
    fun rejectsInvalidAttributesBeforeCreatingABuffer() {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val outOfBounds = object : VertexFormat by format {
            override fun getOffset(index: Int) = 4
        }
        assertThrows(IllegalArgumentException::class.java) { VulkanVertexLayout(outOfBounds, limits) }
        assertThrows(IllegalArgumentException::class.java) { VulkanVertexLayout(format, limits.copy(maxVertexStride = 8)) }
        assertThrows(IllegalArgumentException::class.java) { VulkanVertexLayout(format, limits.copy(maxVertexAttributes = 0)) }
    }
}
