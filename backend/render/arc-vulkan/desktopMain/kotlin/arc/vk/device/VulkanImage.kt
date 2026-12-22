package arc.vk.device

import arc.util.pattern.Cleanable
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_GENERAL
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_SHADER_WRITE_BIT
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.vma.Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE
import org.lwjgl.util.vma.Vma.vmaCreateImage
import org.lwjgl.util.vma.Vma.vmaDestroyImage
import org.lwjgl.util.vma.VmaAllocationCreateInfo
import org.lwjgl.util.vma.VmaAllocationInfo
import org.lwjgl.vulkan.VK10.VK_ACCESS_COLOR_ATTACHMENT_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_SHADER_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_WRITE_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_DEPTH_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_STENCIL_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_UNDEFINED
import org.lwjgl.vulkan.VK10.VK_IMAGE_TILING_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_TYPE_2D
import org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_VERTEX_SHADER_BIT
import org.lwjgl.vulkan.VK10.VK_QUEUE_FAMILY_IGNORED
import org.lwjgl.vulkan.VK10.VK_SAMPLE_COUNT_1_BIT
import org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE
import org.lwjgl.vulkan.VK10.vkCmdPipelineBarrier
import org.lwjgl.vulkan.VK10.vkCreateImageView
import org.lwjgl.vulkan.VK10.vkDestroyImageView
import org.lwjgl.vulkan.VkBufferImageCopy
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkImageCreateInfo
import org.lwjgl.vulkan.VkImageMemoryBarrier
import org.lwjgl.vulkan.VkImageViewCreateInfo

internal class VulkanImage(
    private val device: VulkanDevice,
    val width: Int,
    val height: Int,
    usage: Int,
    colorFormat: Int = VK_FORMAT_R8G8B8A8_UNORM,
    samples: Int = VK_SAMPLE_COUNT_1_BIT
) : Cleanable {

    val depth = usage and org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT != 0
    val handle: Long
    val allocatedBytes: Long
    val view: Long
    val sampleView: Long
    private val allocation: Long
    private val aspect = if (depth) VK_IMAGE_ASPECT_DEPTH_BIT or VK_IMAGE_ASPECT_STENCIL_BIT else VK_IMAGE_ASPECT_COLOR_BIT
    private var layout = VK_IMAGE_LAYOUT_UNDEFINED
    val sampleable get() = layout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL

    init {
        device.checkThread()
        val maximum = device.physical.limits.maxImageDimension2D()
        require(width in 1..maximum && height in 1..maximum) { "Image dimensions must be in 1..$maximum" }

        MemoryStack.stackPush().use { stack ->
            val format = if (depth) device.physical.depthFormat else colorFormat
            val info = VkImageCreateInfo.calloc(stack).`sType$Default`()
                .imageType(VK_IMAGE_TYPE_2D)
                .format(format)
                .mipLevels(1)
                .arrayLayers(1)
                .samples(samples)
                .tiling(VK_IMAGE_TILING_OPTIMAL)
                .usage(usage)
                .sharingMode(VK_SHARING_MODE_EXCLUSIVE)
            info.extent().set(width, height, 1)

            val memory = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE)
            val result = stack.mallocLong(1)
            val block = stack.mallocPointer(1)
            val details = VmaAllocationInfo.calloc(stack)
            vkCheck(vmaCreateImage(device.allocator, info, memory, result, block, details), "Allocate image")
            allocatedBytes = details.size()
            handle = result[0]
            allocation = block[0]

            try {
                val create = VkImageViewCreateInfo.calloc(stack).`sType$Default`()
                    .image(handle)
                    .viewType(VK_IMAGE_VIEW_TYPE_2D)
                    .format(format)
                create.subresourceRange().set(aspect, 0, 1, 0, 1)
                vkCheck(vkCreateImageView(device.handle, create, null, result), "Create image view")
                view = result[0]
                if (depth && samples == 1) {
                    create.subresourceRange().aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT)
                    val status = vkCreateImageView(device.handle, create, null, result)
                    if (status != 0) vkDestroyImageView(device.handle, view, null)
                    vkCheck(status, "Create sampled depth view")
                }
                sampleView = result[0]
            } catch (failure: Throwable) {
                vmaDestroyImage(device.allocator, handle, allocation)
                throw failure
            }
        }
    }

    fun transition(command: VkCommandBuffer, next: Int) {
        if (layout == next && next == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL) return

        barrier(command, handle, aspect, layout, next, device.physical.profile.compute)
        layout = next
    }

    fun copyRegion(stack: MemoryStack): VkBufferImageCopy.Buffer {
        val region = VkBufferImageCopy.calloc(1, stack)
        region.imageSubresource().set(aspect, 0, 0, 1)
        region.imageExtent().set(width, height, 1)
        return region
    }

    override fun cleanup() {
        if (sampleView != view) vkDestroyImageView(device.handle, sampleView, null)
        vkDestroyImageView(device.handle, view, null)
        vmaDestroyImage(device.allocator, handle, allocation)
    }

    companion object {

        fun transitionAttachments(stack: MemoryStack, command: VkCommandBuffer, images: List<VulkanImage>) {
            var start = 0
            while (start < images.size) {
                val first = images[start]
                val from = first.layout
                val to = if (first.depth) VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL else VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
                var end = start + 1
                // Only combine barriers with identical stage/access scopes. Sampling just one MRT output must not stall unrelated colors.
                while (end < images.size && images[end].layout == from && images[end].depth == first.depth) {
                    end++
                }
                val barriers = VkImageMemoryBarrier.calloc(end - start, stack)
                for (index in start until end) {
                    val image = images[index]
                    barriers[index - start].transition(image.handle, image.aspect, from, to)
                }
                recordBarriers(command, barriers, from, to, first.device.physical.profile.compute)
                for (index in start until end) {
                    images[index].layout = to
                }
                start = end
            }
        }

        @Suppress("LongParameterList") // The argument list follows the native call signature.
        fun barrier(command: VkCommandBuffer, image: Long, aspect: Int, from: Int, to: Int, compute: Boolean = false) {
            MemoryStack.stackPush().use { stack ->
                val barriers = VkImageMemoryBarrier.calloc(1, stack)
                barriers[0].transition(image, aspect, from, to)
                recordBarriers(command, barriers, from, to, compute)
            }
        }

        private fun VkImageMemoryBarrier.transition(image: Long, aspect: Int, from: Int, to: Int) {
            `sType$Default`()
                .oldLayout(from)
                .newLayout(to)
                .srcAccessMask(access(from))
                .dstAccessMask(access(to))
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .image(image)
            subresourceRange().set(aspect, 0, 1, 0, 1)
        }

        private fun recordBarriers(command: VkCommandBuffer, barriers: VkImageMemoryBarrier.Buffer, from: Int, to: Int, compute: Boolean) {
            val destination = stages(to, compute)
            val source = if (from == VK_IMAGE_LAYOUT_UNDEFINED) destination else stages(from, compute)
            vkCmdPipelineBarrier(command, source, destination, 0, null, null, barriers)
        }

        private fun stages(layout: Int, compute: Boolean): Int = when (layout) {
            VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL -> VK_PIPELINE_STAGE_TRANSFER_BIT
            VK_IMAGE_LAYOUT_GENERAL -> org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_ALL_COMMANDS_BIT
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL -> VK_PIPELINE_STAGE_VERTEX_SHADER_BIT or VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT or
                    (if (compute) VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT else 0)
            VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL -> VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
            VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL ->
                VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT or VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT or
                        VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
            else -> VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT
        }

        private fun access(layout: Int): Int = when (layout) {
            VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL -> VK_ACCESS_TRANSFER_READ_BIT
            VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL -> VK_ACCESS_TRANSFER_WRITE_BIT
            VK_IMAGE_LAYOUT_GENERAL -> VK_ACCESS_SHADER_READ_BIT or VK_ACCESS_SHADER_WRITE_BIT
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL -> VK_ACCESS_SHADER_READ_BIT
            VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL -> VK_ACCESS_COLOR_ATTACHMENT_READ_BIT or VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
            VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL ->
                VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT or VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT or
                        VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
            else -> 0
        }
    }
}
