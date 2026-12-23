package arc.vk.graphics.vertex

import arc.graphics.GeometryCapabilities
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import arc.graphics.vertex.VertexType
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
    val bindings: List<Binding> = listOf(Binding(0, stride, false))
) {

    // A projected layout can skip leading or internal streams. Its indices still address the original mesh bindings.
    val bindingLimit = (bindings.lastOrNull()?.index ?: -1) + 1

    data class Binding(val index: Int, val stride: Int, val instanced: Boolean)

    data class Attribute(val location: Int, val format: Int, val offset: Int, val binding: Int = 0)

    constructor(layout: VertexLayout) : this(
        layout.streams.first().stride,
        layout.streams.flatMapIndexed { binding, stream ->
            stream.attributes.map {
                val count = if (it.padded) 4 else it.count
                Attribute(it.location, formats.getValue(it.type)[count - 1], it.offset, binding)
            }
        },
        layout.streams.mapIndexed { index, stream -> Binding(index, stream.stride, stream.rate == VertexInputRate.INSTANCE) }
    )

    constructor(format: VertexFormat, limits: GeometryCapabilities) : this(VertexLayout(listOf(VertexBinding(format)))) {
        require(stride <= limits.maxVertexStride) { "Invalid vertex stride $stride" }
        for (attribute in attributes) {
            require(attribute.location < limits.maxVertexAttributes && attribute.offset <= limits.maxAttributeOffset) {
                "Vertex attribute at location ${attribute.location} and offset ${attribute.offset} exceeds device limits"
            }
        }
    }

    companion object {

        val EMPTY = VulkanVertexLayout(0, emptyList(), emptyList())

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
