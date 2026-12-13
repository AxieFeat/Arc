package arc.vk.graphics.vertex

import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import arc.graphics.vertex.VertexType
import arc.graphics.vertex.VertexUsage
import arc.graphics.vertex.forEachAttribute
import arc.vk.device.VulkanDevice
import arc.vk.util.VkUtils.asLimit
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SSCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_USCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16_SSCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16_USCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16_SSCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16_USCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16_SSCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16_USCALED
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32A32_SFLOAT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32A32_SINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32A32_UINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32_SFLOAT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32_SINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32_UINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32_SFLOAT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32_SINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32_UINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32_SFLOAT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32_SINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32_UINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_SNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8_SNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8_UNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8_SNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8_UNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8_SNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8_UNORM

internal data class VulkanVertexLayout(
    val stride: Int,
    val attributes: List<Attribute>,
    val bindings: List<Binding> = listOf(Binding(stride, false))
) {

    data class Binding(val stride: Int, val instanced: Boolean)

    data class Attribute(val location: Int, val format: Int, val offset: Int, val binding: Int = 0)

    constructor(layout: VertexLayout) : this(
        layout.streams.first().stride,
        layout.streams.flatMapIndexed { binding, stream ->
            stream.attributes.map {
                val count = if (it.padded) 4 else it.count
                Attribute(it.location, formats.getValue(it.type)[count - 1], it.offset, binding)
            }
        },
        layout.streams.map { Binding(it.stride, it.rate == VertexInputRate.INSTANCE) }
    )

    constructor(device: VulkanDevice, format: VertexFormat) : this(
        format.nextOffset,
        buildList {
            val limits = device.physical.limits
            format.forEachAttribute { index, element, offset ->
                require(index < limits.maxVertexInputAttributes().asLimit() && offset <= limits.maxVertexInputAttributeOffset().asLimit())
                require(offset % element.type.size == 0 && format.nextOffset % element.type.size == 0) {
                    "Misaligned vertex element ${element.name}"
                }

                // Three-byte vertex formats are optional. Arc normals have one padding byte.
                val padded = element.type.size == 1 && element.count == 3 &&
                        format.elements.getOrNull(index + 1)?.usage == VertexUsage.PADDING
                val count = if (padded) 4 else element.count
                add(Attribute(index, formats.getValue(element.type)[count - 1], offset))
            }
        }
    ) {
        require(stride in 1..device.physical.limits.maxVertexInputBindingStride().asLimit()) { "Invalid vertex stride $stride" }
    }

    companion object {

        val EMPTY = VulkanVertexLayout(0, emptyList())

        private val formats = mapOf(
            VertexType.FLOAT to intArrayOf(
                VK_FORMAT_R32_SFLOAT, VK_FORMAT_R32G32_SFLOAT, VK_FORMAT_R32G32B32_SFLOAT, VK_FORMAT_R32G32B32A32_SFLOAT
            ),
            VertexType.UBYTE to intArrayOf(
                VK_FORMAT_R8_UNORM, VK_FORMAT_R8G8_UNORM, VK_FORMAT_R8G8B8_UNORM, VK_FORMAT_R8G8B8A8_UNORM
            ),
            VertexType.BYTE to intArrayOf(
                VK_FORMAT_R8_SNORM, VK_FORMAT_R8G8_SNORM, VK_FORMAT_R8G8B8_SNORM, VK_FORMAT_R8G8B8A8_SNORM
            ),
            VertexType.USHORT to intArrayOf(
                VK_FORMAT_R16_USCALED, VK_FORMAT_R16G16_USCALED, VK_FORMAT_R16G16B16_USCALED, VK_FORMAT_R16G16B16A16_USCALED
            ),
            VertexType.SHORT to intArrayOf(
                VK_FORMAT_R16_SSCALED, VK_FORMAT_R16G16_SSCALED, VK_FORMAT_R16G16B16_SSCALED, VK_FORMAT_R16G16B16A16_SSCALED
            ),
            VertexType.UINT to intArrayOf(
                VK_FORMAT_R32_UINT, VK_FORMAT_R32G32_UINT, VK_FORMAT_R32G32B32_UINT, VK_FORMAT_R32G32B32A32_UINT
            ),
            VertexType.INT to intArrayOf(
                VK_FORMAT_R32_SINT, VK_FORMAT_R32G32_SINT, VK_FORMAT_R32G32B32_SINT, VK_FORMAT_R32G32B32A32_SINT
            )
        )
    }
}
