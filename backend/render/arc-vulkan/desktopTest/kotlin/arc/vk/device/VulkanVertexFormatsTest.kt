package arc.vk.device

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_UNDEFINED

class VulkanVertexFormatsTest {

    @Test
    fun cachesPositiveAndNegative() {
        val queried = mutableListOf<Int>()
        val extended = Int.MAX_VALUE
        val formats = VulkanVertexFormats { format, _ ->
            queried.add(format)
            if (format == VK_FORMAT_R8G8B8A8_UNORM) VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT or VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT
            else VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT
        }
        MemoryStack.stackPush().use { stack ->
            assertTrue(queried.isEmpty())
            repeat(3) {
                assertTrue(formats.supports(VK_FORMAT_R8G8B8A8_UNORM, stack))
                assertFalse(formats.supports(VK_FORMAT_UNDEFINED, stack))
            }
            assertFalse(formats.supports(extended, stack))
            assertFalse(formats.supports(extended, stack))
            assertEquals(listOf(VK_FORMAT_R8G8B8A8_UNORM, VK_FORMAT_UNDEFINED, extended), queried)
        }
    }

    @Test
    fun keepsDevicesIndependent() {
        var firstReads = 0
        var secondReads = 0
        val first = VulkanVertexFormats { _, _ ->
            firstReads++
            VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
        }
        val second = VulkanVertexFormats { _, _ ->
            secondReads++
            0
        }
        MemoryStack.stackPush().use { stack ->
            repeat(3) {
                assertTrue(first.supports(VK_FORMAT_R8G8B8A8_UNORM, stack))
                assertFalse(second.supports(VK_FORMAT_R8G8B8A8_UNORM, stack))
            }
        }
        assertEquals(1, firstReads)
        assertEquals(1, secondReads)
    }

    @Test
    fun retriesUnfinishedQueries() {
        var reads = 0
        val formats = VulkanVertexFormats { _, _ ->
            check(++reads > 1) { "Injected query failure" }
            VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
        }
        MemoryStack.stackPush().use { stack ->
            assertThrows(IllegalStateException::class.java) { formats.supports(VK_FORMAT_R8G8B8A8_UNORM, stack) }
            repeat(2) { assertTrue(formats.supports(VK_FORMAT_R8G8B8A8_UNORM, stack)) }
        }
        assertEquals(2, reads)
    }
}
